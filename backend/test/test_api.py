from datetime import datetime

from support import (ADMIN, FAVORITES, PLAN, RECENT, REMINDERS, STATS,
                     ApiTest, Client, activity, ids)


class AccountTests(ApiTest):
    def test_registration_login_session_and_profile(self):
        guest = Client(self)
        account = dict(username="  User_Test ", displayName="  小林  ", password=" abc12345 ")
        guest("POST", "auth/register", account, 403, "CSRF_FAILED")
        guest.csrf()
        for invalid in (dict(role="ADMIN"), dict(username="ab"), dict(password="short"),
                        dict(displayName=" "), dict(username="a-x"), dict(displayName="名" * 51)):
            guest("POST", "auth/register", account | invalid, 400, "INVALID_ARGUMENT")
        profile = guest("POST", "auth/register", account, 201)
        self.assertEqual(profile, dict(id=profile["id"], username="user_test", displayName="小林",
                                       bio=None, role="STUDENT"))
        guest("GET", "me/profile", status=401, error="AUTH_REQUIRED")
        guest("POST", "auth/register", account | dict(username="user_test"), 409, "USERNAME_TAKEN")
        guest("POST", "auth/login", dict(username="user_test", password="abc12345"), 401, "INVALID_CREDENTIALS")
        old = guest.csrf()
        guest.login("USER_TEST", account["password"])
        self.assertEqual(guest.profile, profile)
        update = dict(displayName=" 新昵称 ", bio=" 测试简介 ")
        guest("PUT", "me/profile", update, 403, "CSRF_FAILED", headers={"X-CSRF-TOKEN": old})
        guest("PUT", "me/profile", update | dict(bio="a" * 201), 400, "INVALID_ARGUMENT")
        saved = guest("PUT", "me/profile", update)
        self.assertEqual(saved, profile | dict(displayName="新昵称", bio="测试简介"))
        self.assertEqual(guest("GET", "me/profile"), saved)
        self.assertIsNone(guest("PUT", "me/profile", update | dict(bio="  "))["bio"])
        guest("POST", "auth/logout", status=204)
        guest("POST", "auth/logout", status=401, error="AUTH_REQUIRED")
        guest("GET", "me/profile", status=401, error="AUTH_REQUIRED")

    def test_json_and_query_validation(self):
        s = self.student
        s("PUT", "me/profile", status=415, error="UNSUPPORTED_MEDIA_TYPE", data="{}",
          headers={"Content-Type": "text/plain"})
        for raw in ('{"bio":null,"bio":null,"displayName":"abc"}', "null", "[]", "{}{}"):
            err = s("PUT", "me/profile", status=400, error="INVALID_ARGUMENT", data=raw,
                    headers={"Content-Type": "application/json"})
            self.assertEqual(err["fieldErrors"][0]["field"], "body")
        admin = self.admin()
        for method, path in (("GET", PLAN), ("GET", REMINDERS), ("PUT", PLAN + "/101"),
                             ("DELETE", PLAN + "/101"), ("GET", "activities/101/conflicts"),
                             ("GET", STATS), ("GET", ADMIN + "/101/registrations")):
            client = admin if path.startswith("admin/") else s
            client(method, path, {}, 400, "INVALID_ARGUMENT")
            client(method, path + "?unexpected=true", status=400, error="INVALID_ARGUMENT")

    def test_access_control_and_error_priority(self):
        guest = Client(self)
        admin_routes = [("GET", ADMIN), ("POST", ADMIN), ("PUT", ADMIN + "/101"),
                        ("PUT", ADMIN + "/101/publication-status"), ("GET", STATS),
                        ("GET", ADMIN + "/101/registrations")]
        for method, path in admin_routes:
            self.student(method, path, status=403, error="ADMIN_REQUIRED", headers={"X-CSRF-TOKEN": None})
        routes = [("GET", PLAN), ("GET", REMINDERS), ("PUT", PLAN + "/101"),
                  ("DELETE", PLAN + "/101"), ("GET", "activities/101/conflicts"),
                  ("GET", "activities"), ("GET", "activities/101"), ("GET", RECENT),
                  ("GET", FAVORITES), ("POST", RECENT + "/101"), ("PUT", FAVORITES + "/101"),
                  ("DELETE", FAVORITES + "/101"), ("POST", "auth/logout"),
                  ("GET", "me/profile"), ("PUT", "me/profile")]
        for method, path in routes + admin_routes:
            guest(method, path, status=401, error="AUTH_REQUIRED")
        admin = self.admin()
        for collection, client in ((admin_routes, admin), (routes, self.student)):
            for method, path in collection:
                if method != "GET":
                    client(method, path, status=403, error="CSRF_FAILED", headers={"X-CSRF-TOKEN": None})


class DiscoveryTests(ApiTest):
    def test_search_filter_sort_and_popularity(self):
        s = self.student
        catalog = s("GET", "activities")
        self.assertEqual(set(ids(catalog["items"])), set(range(101, 109)))
        detail = s("GET", "activities/101")
        self.assertTrue(detail["organizer"] and detail["description"])
        filters = dict(keyword="摄影", college=detail["college"], category=detail["category"], status="UPCOMING")
        found = s("GET", "activities", params=filters)
        self.assertEqual(ids(found["items"]), [101])
        self.assertEqual(found["categories"], catalog["categories"])
        self.assertEqual(found["colleges"], catalog["colleges"])
        for keyword in ("%", "_", "\\"):
            self.assertEqual(s("GET", "activities", params={"keyword": keyword})["items"], [])
        for sort in ("start_asc", "start_desc"):
            items = s("GET", "activities?sort=" + sort)["items"]
            times = [item["startAt"] for item in items]
            self.assertEqual(times, sorted(times, reverse=sort == "start_desc"))
        for query in ("sort=wrong", "fitSchedule=1", "category=" + "x" * 33):
            s("GET", "activities?" + query, status=400, error="INVALID_ARGUMENT")
        s("PUT", PLAN + "/101")
        self.assertEqual(s("GET", "activities?sort=popular_desc")["items"][0]["id"], 101)
        self.assertEqual(s("GET", "activities/101")["registrationCount"], 1)
        fit = ids(s("GET", "activities?fitSchedule=true")["items"])
        self.assertIn(103, fit)
        self.assertFalse({101, 102, 105, 106}.intersection(fit))
        s("DELETE", PLAN + "/101")
        self.assertIn(102, ids(s("GET", "activities?fitSchedule=true")["items"]))
        self.assertEqual(s("GET", "activities/101")["registrationCount"], 0)

    def test_views_favorites_and_user_isolation(self):
        s = self.student
        for _ in range(2):
            s("POST", RECENT + "/101", status=204)
            self.assertEqual(s("PUT", FAVORITES + "/101"), {"activityId": 101, "favorited": True})
        views = s("GET", RECENT)["items"]
        self.assertEqual(ids(views), [101])
        self.assertTrue(views[0]["lastViewedAt"].endswith("Z"))
        self.assertTrue(views[0]["favorited"])
        self.assertFalse(views[0]["registered"])
        s("PUT", PLAN + "/101")
        self.assertTrue(s("GET", FAVORITES)["items"][0]["registered"])
        other = self.login("demo_student_2", "demo-only-2!")
        for path in (RECENT, FAVORITES, PLAN):
            self.assertEqual(other("GET", path)["items"], [])
        for _ in range(2):
            self.assertFalse(s("DELETE", FAVORITES + "/101")["favorited"])
        self.assertTrue(s("GET", "activities/101")["registered"])
        self.assertEqual(s("GET", FAVORITES)["items"], [])

    def test_recent_limit(self):
        admin, s = self.admin(), self.student
        keys = list(range(101, 109)) + [self.create(admin, activity()) for _ in range(13)]
        for key in keys:
            s("POST", f"{RECENT}/{key}", status=204)
        recent = s("GET", RECENT)["items"]
        self.assertEqual(len(recent), 20)
        self.assertEqual(recent, sorted(recent, key=lambda row: (-datetime.fromisoformat(
            row["lastViewedAt"].replace("Z", "+00:00")).timestamp(), row["id"])))

    def test_persistence_after_backend_restart(self):
        admin, s = self.admin(), self.student
        key = self.create(admin, activity(title="重启前"))
        admin("PUT", f"{ADMIN}/{key}", activity(title="重启后可见"))
        saved = s("PUT", "me/profile", dict(displayName="新昵称", bio="介绍"))
        s("PUT", f"{PLAN}/{key}")
        s("PUT", f"{FAVORITES}/{key}")
        s("POST", f"{RECENT}/{key}", status=204)
        self.stack.restart()
        s = self.login()
        self.assertEqual(s("GET", "me/profile"), saved)
        for path in (PLAN, RECENT, FAVORITES):
            item, = s("GET", path)["items"]
            self.assertEqual((item["id"], item["title"]), (key, "重启后可见"))
            self.assertTrue(item["registered"] and item["favorited"])
        self.assertEqual(self.roster(self.admin(), key)[0]["displayName"], saved["displayName"])
