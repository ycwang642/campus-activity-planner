from datetime import datetime, timedelta

from support import ADMIN, FAVORITES, PLAN, RECENT, SHANGHAI, STATS, ApiTest, activity, ids, utc


class AdminTests(ApiTest):
    def test_create_filter_edit_and_validate(self):
        admin = self.admin()
        self.assertEqual(admin.profile["role"], "ADMIN")
        start = datetime.now(SHANGHAI) + timedelta(days=5)
        event = activity(start, title="SQL_workshop", capacity=5)
        for invalid in (dict(endAt=event["startAt"]), dict(capacity=0), dict(capacity=2.5),
                        dict(registrationDeadline=event["endAt"]), dict(publicationStatus="PUBLISHED"),
                        dict(imageUrl="//missing"), dict(category="  "), dict(startAt="2026-03-01")):
            admin("POST", ADMIN, event | invalid, 400, "INVALID_ARGUMENT")
        key = self.create(admin, event, publish=False)
        filters = dict(keyword="sql_", college=event["college"], category=event["category"],
                       startFrom=event["startAt"], startTo=event["endAt"], publicationStatus="DRAFT")
        self.assertEqual(ids(admin("GET", ADMIN, params=filters)["items"]), [key])
        self.assertEqual(admin("GET", ADMIN, params=dict(startTo=event["startAt"], keyword="sql_"))["items"], [])
        admin("GET", ADMIN, params=dict(startFrom=event["endAt"], startTo=event["startAt"]),
              status=400, error="INVALID_ARGUMENT")
        changed = event | dict(title="数据库实践", registrationDeadline=utc(start - timedelta(hours=2)))
        result = admin("PUT", f"{ADMIN}/{key}", changed)
        self.assertEqual(result, dict(changed, id=key, publicationStatus="DRAFT", registrationCount=0))
        admin("PUT", f"{ADMIN}/{key}/publication-status", dict(publicationStatus="bad"), 400, "INVALID_ARGUMENT")
        self.publish(admin, key, "PUBLISHED")
        self.assertEqual(self.student("GET", f"activities/{key}")["title"], changed["title"])

    def test_visibility_and_retained_registrations(self):
        admin, s = self.admin(), self.student
        key = self.create(admin, activity(), publish=False)
        for state in ("DRAFT", "UNPUBLISHED"):
            if state == "UNPUBLISHED":
                self.publish(admin, key, "PUBLISHED")
                s("PUT", f"{PLAN}/{key}")
                s("PUT", f"{FAVORITES}/{key}")
                s("POST", f"{RECENT}/{key}", status=204)
                self.publish(admin, key, state)
            for method, path in (("GET", f"activities/{key}"), ("GET", f"activities/{key}/conflicts"),
                                 ("POST", f"{RECENT}/{key}"), ("PUT", f"{FAVORITES}/{key}"),
                                 ("PUT", f"{PLAN}/{key}")):
                s(method, path, status=404, error="ACTIVITY_NOT_FOUND")
            for path in ("activities", RECENT, FAVORITES):
                self.assertNotIn(key, ids(s("GET", path)["items"]))
        self.assertEqual(ids(s("GET", PLAN)["items"]), [key])
        plan_item, = s("GET", PLAN)["items"]
        self.assertEqual(plan_item["publicationStatus"], "UNPUBLISHED")
        self.assertEqual(len(self.roster(admin, key)), 1)
        self.assertFalse(s("DELETE", f"{PLAN}/{key}")["registered"])
        self.assertEqual(self.roster(admin, key), [])
        self.assertEqual(s("GET", PLAN)["items"], [])
        self.publish(admin, key, "PUBLISHED")
        self.assertEqual(ids(s("GET", FAVORITES)["items"]), [key])
        s("PUT", f"{PLAN}/{key}")
        self.publish(admin, key, "DRAFT")
        draft_item, = s("GET", PLAN)["items"]
        self.assertEqual(draft_item["publicationStatus"], "DRAFT")
        s("DELETE", f"{PLAN}/{key}")

    def test_roster_and_capacity_edit(self):
        admin, s = self.admin(), self.student
        other = self.login("demo_student_2", "demo-only-2!")
        key = self.create(admin, activity(capacity=2))
        for person in (other, s):
            person("PUT", f"{PLAN}/{key}")
        rows = self.roster(admin, key)
        self.assertEqual(len(rows), 2)
        self.assertEqual(rows, sorted(rows, key=lambda r: (r["registeredAt"], r["userId"])))
        expected = {person.profile["id"]: person.profile for person in (s, other)}
        for row in rows:
            profile = expected.pop(row["userId"])
            self.assertEqual(set(row), {"userId", "username", "displayName", "registeredAt"})
            self.assertEqual((row["username"], row["displayName"]), (profile["username"], profile["displayName"]))
            self.assertRegex(row["registeredAt"], r"^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ$")
        admin("PUT", f"{ADMIN}/{key}", activity(capacity=1), 409, "CAPACITY_BELOW_REGISTRATIONS")
        self.assertEqual(s("GET", f"activities/{key}")["capacity"], 2)
        other("DELETE", f"{PLAN}/{key}")
        self.assertEqual(admin("PUT", f"{ADMIN}/{key}", activity(capacity=1))["registrationCount"], 1)
        self.assertEqual(self.roster(admin, key)[0]["userId"], s.profile["id"])

    def test_statistics_all_states_and_active_counts(self):
        admin, s = self.admin(), self.student
        other = self.login("demo_student_2", "demo-only-2!")
        before = admin("GET", STATS)
        self.assertEqual((before["activityTotal"], before["registrationTotal"]), (8, 0))
        a = self.create(admin, activity(college="B", category="X"))
        b = self.create(admin, activity(college="A", category="Y"))
        self.create(admin, activity(college="A", category="X"), publish=False)
        self.create(admin, activity(college="C", category="Z"), publish=False)
        for client in (s, other):
            client("PUT", f"{PLAN}/{a}")
        s("PUT", f"{PLAN}/{b}?allowConflict=true")
        self.publish(admin, a, "UNPUBLISHED")
        stats = admin("GET", STATS)
        self.assertEqual((stats["activityTotal"], stats["registrationTotal"]), (12, 3))
        for field, key, expected in (("byCollege", "college", [("A", 2, 1), ("B", 1, 2), ("C", 1, 0)]),
                                     ("byCategory", "category", [("X", 2, 2), ("Y", 1, 1), ("Z", 1, 0)])):
            rows = stats[field]
            self.assertEqual(sum(row["activityCount"] for row in rows), 12)
            self.assertEqual(sum(row["registrationCount"] for row in rows), 3)
            self.assertEqual([(r[key], r["activityCount"], r["registrationCount"]) for r in rows
                              if r[key].isascii()], expected)
        s("DELETE", f"{PLAN}/{a}")
        self.assertEqual(admin("GET", STATS)["registrationTotal"], 2)
