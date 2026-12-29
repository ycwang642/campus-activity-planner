from datetime import datetime, timedelta

from support import ADMIN, PLAN, REMINDERS, SHANGHAI, ApiTest, activity, ids, utc


class RegistrationTests(ApiTest):
    def test_conflicts_and_override(self):
        s = self.student
        self.assertEqual(s("GET", "activities/101/conflicts"), {"conflicts": []})
        s("PUT", PLAN + "/101")
        self.assertEqual(s("GET", "activities/101/conflicts")["conflicts"], [])
        self.assertEqual(s("GET", "activities/103/conflicts")["conflicts"], [])
        detail = s("GET", "activities/101")
        conflict = s("GET", "activities/102/conflicts")
        self.assertEqual(conflict, {"conflicts": [{k: detail[k] for k in ("id", "title", "startAt", "endAt")}]})
        failure = s("PUT", PLAN + "/102?allowConflict=false", status=409, error="SCHEDULE_CONFLICT")
        self.assertEqual(failure["details"], conflict)
        self.assertFalse(s("GET", "activities/102")["registered"])
        self.assertTrue(s("PUT", PLAN + "/102?allowConflict=true")["registered"])
        unlimited = s("PUT", PLAN + "/103")
        self.assertIsNone(unlimited["remainingCapacity"])
        self.assertTrue(unlimited["registrationOpen"])
        self.assertEqual(ids(s("GET", PLAN)["items"]), [101, 102, 103])

    def test_conflict_list_order_and_recheck(self):
        admin = self.admin()
        start = datetime.now(SHANGHAI) + timedelta(days=10)
        a, b, c = [self.create(admin, activity(start)) for _ in range(3)]
        s = self.student
        self.assertEqual(s("GET", f"activities/{c}/conflicts")["conflicts"], [])
        for key in (b, a):
            s("PUT", f"{PLAN}/{key}?allowConflict=true")
        denied = s("PUT", f"{PLAN}/{c}", status=409, error="SCHEDULE_CONFLICT")
        self.assertEqual(ids(denied["details"]["conflicts"]), [a, b])
        s("DELETE", f"{PLAN}/{a}")
        s("DELETE", f"{PLAN}/{b}")
        self.assertTrue(s("PUT", f"{PLAN}/{c}")["registered"])

    def test_capacity_idempotence_and_release(self):
        s, other, admin = self.student, self.login("demo_student_2", "demo-only-2!"), self.admin()
        path = PLAN + "/107"
        self.assertEqual(self.roster(admin, 107), [])
        full = dict(activityId=107, registered=True, registrationCount=1, remainingCapacity=0,
                    registrationOpen=False, registrationClosedReason="REGISTRATION_FULL")
        self.assertEqual(s("PUT", path), full)
        original = self.roster(admin, 107)
        self.assertEqual(s("PUT", path), full)
        self.assertEqual(self.roster(admin, 107), original)
        other("PUT", path + "?allowConflict=true", status=409, error="REGISTRATION_FULL")
        self.assertEqual(other("GET", PLAN)["items"], [])
        for _ in range(2):
            self.assertEqual(s("DELETE", path), dict(activityId=107, registered=False, registrationCount=0,
                                                     remainingCapacity=1, registrationOpen=True,
                                                     registrationClosedReason=None))
        self.assertEqual(other("PUT", path), full)
        self.assertEqual(self.roster(admin, 107)[0]["userId"], other.profile["id"])

    def test_deadline_precedes_full_and_never_prevents_cancel(self):
        s, admin = self.student, self.admin()
        for key in (105, 106):
            s("PUT", f"{PLAN}/{key}?allowConflict=true", status=409, error="REGISTRATION_CLOSED")
        event = activity(capacity=1)
        key = self.create(admin, event)
        path = f"{PLAN}/{key}"
        s("PUT", path)
        event["registrationDeadline"] = utc(datetime.now(SHANGHAI) - timedelta(hours=1))
        admin("PUT", f"{ADMIN}/{key}", event)
        self.assertEqual(s("PUT", path)["registrationClosedReason"], "REGISTRATION_CLOSED")
        other = self.login("demo_student_2", "demo-only-2!")
        other("PUT", path, status=409, error="REGISTRATION_CLOSED")
        self.assertEqual(s("DELETE", path)["registrationCount"], 0)
        self.assertEqual(s("GET", PLAN)["items"], [])

    def test_plan_filters_reminders_and_shanghai_midnight(self):
        admin, s = self.admin(), self.student
        now = datetime.now(SHANGHAI)
        midnight = (now + timedelta(days=1)).replace(hour=0, minute=0, second=0, microsecond=0)
        later = midnight + timedelta(days=1)
        starts = [midnight, later, midnight + timedelta(hours=1)]
        if now + timedelta(minutes=5) < midnight:
            starts.append(now + timedelta(minutes=5))
        keys = [self.create(admin, activity(start, endAt=utc(start + timedelta(minutes=1)))) for start in starts]
        for key in keys:
            s("PUT", f"{PLAN}/{key}")
        today = keys[3:]
        tomorrow = [keys[0], keys[2]]
        date_range = f"from={midnight.date()}&to={later.date()}"
        items = s("GET", PLAN + "?status=UPCOMING&" + date_range)["items"]
        self.assertEqual(ids(items), tomorrow)
        self.assertTrue(all(item["registered"] for item in items))
        for item in items:
            detail = s("GET", f"activities/{item['id']}")
            self.assertEqual(item, {k: v for k, v in detail.items() if k not in ("description", "organizer")})
        reminders = s("GET", REMINDERS)
        self.assertEqual(ids(reminders["today"]), today)
        self.assertEqual(reminders["tomorrow"], items)
        self.assertEqual(ids(s("GET", PLAN)["items"]), today + tomorrow + [keys[1]])
        s("DELETE", f"{PLAN}/{keys[0]}")
        self.assertEqual(ids(s("GET", REMINDERS)["tomorrow"]), [keys[2]])
        self.assertEqual(ids(s("GET", PLAN + "?" + date_range)["items"]), [keys[2]])

    def test_plan_includes_ongoing_and_ended(self):
        admin, s = self.admin(), self.student
        now = datetime.now(SHANGHAI)
        for status, offset in (("ONGOING", 30), ("ENDED", 120)):
            key = self.create(admin, activity())
            s("PUT", f"{PLAN}/{key}")
            admin("PUT", f"{ADMIN}/{key}", activity(now - timedelta(minutes=offset)))
            items = s("GET", f"{PLAN}?status={status}")["items"]
            self.assertEqual(ids(items), [key])
            self.assertEqual(items[0]["status"], status)
        self.assertEqual(s("GET", REMINDERS), {"today": [], "tomorrow": []})
        self.assertEqual(s("GET", PLAN + "?status=UPCOMING")["items"], [])

    def test_hidden_registration_status_in_plan_and_reminders(self):
        admin, s = self.admin(), self.student
        now = datetime.now(SHANGHAI)
        start = (now + timedelta(days=1)).replace(hour=10, minute=0, second=0, microsecond=0)
        key = self.create(admin, activity(start, endAt=utc(start + timedelta(hours=1))))
        s("PUT", f"{PLAN}/{key}")
        self.publish(admin, key, "UNPUBLISHED")

        item, = [item for item in s("GET", PLAN)["items"] if item["id"] == key]
        self.assertEqual(item["publicationStatus"], "UNPUBLISHED")
        reminder, = [item for item in s("GET", REMINDERS)["tomorrow"] if item["id"] == key]
        self.assertEqual(reminder["publicationStatus"], "UNPUBLISHED")
        self.assertEqual(s("DELETE", f"{PLAN}/{key}")["registered"], False)
        self.assertNotIn(key, ids(s("GET", PLAN)["items"]))

    def test_invalid_input_and_unknown_ids(self):
        s = self.student
        for query, field in (("from=2026-01-01", "to"), ("to=2026-01-01", "from"),
                             ("from=2026-02-29&to=2026-03-01", "from"),
                             ("from=2026-02-01&to=2026-02-01", "to"),
                             ("from=2026-02-01&to=2026-01-01", "to"),
                             ("status=upcoming", "status"), ("status=ENDED&status=ONGOING", "status")):
            err = s("GET", PLAN + "?" + query, status=400, error="INVALID_ARGUMENT")
            self.assertEqual(err["fieldErrors"][0]["field"], field)
        for method, path in (("GET", "activities/{}/conflicts"), ("PUT", PLAN + "/{}"),
                             ("DELETE", PLAN + "/{}"), ("GET", ADMIN + "/{}/registrations")):
            client = self.admin() if path.startswith(ADMIN) else s
            for key in ("0", "-1", "abc", "4294967296"):
                client(method, path.format(key), status=400, error="INVALID_ARGUMENT")
            client(method, path.format(4294967295), status=404, error="ACTIVITY_NOT_FOUND")
        for flag in ("", "TRUE", "1", "false&allowConflict=true"):
            s("PUT", PLAN + "/101?allowConflict=" + flag, status=400, error="INVALID_ARGUMENT")
        self.assertTrue(s("PUT", PLAN + "/00101")["registered"])
