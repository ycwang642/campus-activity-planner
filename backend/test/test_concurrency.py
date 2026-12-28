from concurrent.futures import ThreadPoolExecutor
from threading import Barrier

from support import ADMIN, FAVORITES, PLAN, RECENT, STATS, ApiTest, Client, activity, ids


def race(*operations):
    """Release separate HTTP clients together and surface exceptions from every worker."""
    ready = Barrier(len(operations), timeout=15)

    def run(operation):
        ready.wait()
        return operation()

    with ThreadPoolExecutor(max_workers=len(operations)) as pool:
        return list(pool.map(run, operations))


class ConcurrencyTests(ApiTest):
    def test_same_username_registration_race(self):
        first, second = Client(self), Client(self)
        first.csrf()
        second.csrf()
        fields = dict(password="student-test", displayName="并发注册")
        results = race(
            lambda: first("POST", "auth/register", dict(fields, username="New_User"), (201, 409), "USERNAME_TAKEN"),
            lambda: second("POST", "auth/register", dict(fields, username="new_user"), (201, 409), "USERNAME_TAKEN"))
        profile, = [r for r in results if "id" in r]
        self.assertEqual(self.login("new_user", fields["password"]).profile, profile)

    def test_repeated_favorites_and_views(self):
        sessions = [self.student, self.login(), self.login()]
        for method, path, status in (("PUT", FAVORITES, 200), ("POST", RECENT, 204)):
            race(*(lambda s=s: s(method, path + "/101", status=status) for s in sessions))
            self.assertEqual(ids(self.student("GET", path)["items"]), [101])
        race(*(lambda s=s: s("DELETE", FAVORITES + "/101") for s in sessions))
        self.assertEqual(self.student("GET", FAVORITES)["items"], [])
        self.assertEqual(ids(self.student("GET", RECENT)["items"]), [101])

    def test_last_seat_with_six_students(self):
        admin = self.admin()
        students = [self.student, self.login("demo_student_2", "demo-only-2!")]
        for i in range(4):
            guest = Client(self)
            guest.csrf()
            account = dict(username=f"runner_{i}", password="test-only-123")
            guest("POST", "auth/register", dict(account, displayName=f"学生{i}"), 201)
            students.append(guest.login(**account))
        for _ in range(3):
            results = race(*(lambda s=s: s("PUT", PLAN + "/107", status=(200, 409), error="REGISTRATION_FULL")
                             for s in students))
            winners = [s for s, result in zip(students, results) if result.get("registered")]
            self.assertEqual(len(winners), 1)
            winner, = winners
            row, = self.roster(admin, 107)
            self.assertEqual(row["userId"], winner.profile["id"])
            self.assertEqual(admin("GET", STATS)["registrationTotal"], 1)
            self.assertEqual(winner("DELETE", PLAN + "/107")["remainingCapacity"], 1)

    def test_duplicate_register_cancel_and_opposite_writes(self):
        # Distinct sessions for one user prevent servlet-session synchronization from masking database races.
        admin = self.admin()
        students = [self.student] + [self.login() for _ in range(3)]
        path = PLAN + "/101"
        for method, count in (("PUT", 1), ("DELETE", 0)):
            results = race(*(lambda s=s: s(method, path) for s in students))
            self.assertEqual([r["registrationCount"] for r in results], [count] * len(students))
            self.assertEqual(len(self.roster(admin, 101)), count)
        for _ in range(5):
            added, removed = race(lambda: students[0]("PUT", path), lambda: students[1]("DELETE", path))
            self.assertEqual((added["registrationCount"], removed["registrationCount"]), (1, 0))
            detail = self.student("GET", "activities/101")
            actual = len(self.roster(admin, 101))
            self.assertIn(actual, (0, 1))
            self.assertEqual(detail["registrationCount"], actual)
            self.assertEqual(detail["registered"], bool(actual))
            self.assertEqual(ids(self.student("GET", PLAN)["items"]), [101] if actual else [])

    def test_simultaneous_conflicting_activities_for_one_user(self):
        s, second_session = self.student, self.login()
        for _ in range(4):
            results = race(
                lambda: s("PUT", PLAN + "/101", status=(200, 409), error="SCHEDULE_CONFLICT"),
                lambda: second_session("PUT", PLAN + "/102", status=(200, 409), error="SCHEDULE_CONFLICT"))
            winner, = [r["activityId"] for r in results if r.get("registered")]
            loser, = [r for r in results if "code" in r]
            self.assertEqual(ids(loser["details"]["conflicts"]), [winner])
            self.assertEqual(ids(s("GET", PLAN)["items"]), [winner])
            s("DELETE", f"{PLAN}/{winner}")

    def test_capacity_reduction_racing_registration(self):
        admin, s = self.admin(), self.student
        other = self.login("demo_student_2", "demo-only-2!")
        for _ in range(4):
            event = activity(capacity=2)
            key = self.create(admin, event)
            path = f"{PLAN}/{key}"
            s("PUT", path)
            edit, signup = race(
                lambda: admin("PUT", f"{ADMIN}/{key}", dict(event, capacity=1),
                              (200, 409), "CAPACITY_BELOW_REGISTRATIONS"),
                lambda: other("PUT", path, status=(200, 409), error="REGISTRATION_FULL"))
            self.assertNotEqual("code" in edit, "code" in signup)
            expected = 2 if signup.get("registered") else 1
            detail = s("GET", f"activities/{key}")
            self.assertEqual((detail["capacity"], detail["registrationCount"]), (expected, expected))
            self.assertEqual(len(self.roster(admin, key)), expected)
            for client in (s, other):
                client("DELETE", path)

    def test_unpublish_and_statistics_during_registration(self):
        admin, reader, s = self.admin(), self.admin(), self.student
        for _ in range(4):
            key = self.create(admin, activity())
            path = f"{PLAN}/{key}"
            _, signup, stats = race(
                lambda: self.publish(admin, key, "UNPUBLISHED"),
                lambda: s("PUT", path, status=(200, 404), error="ACTIVITY_NOT_FOUND"),
                lambda: reader("GET", STATS))
            for field in ("byCollege", "byCategory"):
                self.assertEqual(sum(r["registrationCount"] for r in stats[field]), stats["registrationTotal"])
            count = 1 if signup.get("registered") else 0
            self.assertEqual(len(self.roster(admin, key)), count)
            self.assertEqual(admin("GET", STATS)["registrationTotal"], count)
            s("PUT", path, status=404, error="ACTIVITY_NOT_FOUND")
            s("DELETE", path)
