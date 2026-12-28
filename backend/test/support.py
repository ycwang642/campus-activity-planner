import re
import unittest
from datetime import datetime, timedelta, timezone

import requests


ADMIN = "admin/activities"
PLAN = "me/activities"
REMINDERS = "me/activity-reminders"
STATS = "admin/statistics"
FAVORITES = "me/favorite-activities"
RECENT = "me/recent-activities"
SHANGHAI = timezone(timedelta(hours=8))


def utc(value):
    return value.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def activity(start=None, **changes):
    start = start or datetime.now(SHANGHAI) + timedelta(days=7)
    return dict(title="并发工作坊", college="测试学院", category="实验", location="教室 101",
                organizer="技术社", description="课程介绍", imageUrl="/images/test.jpg",
                startAt=utc(start), endAt=utc(start + timedelta(hours=1)),
                registrationDeadline=None, capacity=None) | changes


def ids(items):
    return [item["id"] for item in items]


class Client:
    def __init__(self, case):
        self.case = case
        self.session = requests.Session()
        self.session.trust_env = False
        case.addCleanup(self.session.close)

    def __call__(self, method, path, body=None, status=200, error=None, **options):
        response = self.session.request(method, self.case.stack.url + path, json=body,
                                        timeout=20, allow_redirects=False, **options)
        expected = status if isinstance(status, tuple) else (status,)
        self.case.assertIn(response.status_code, expected, f"{method} {path}: {response.text[:500]}")
        self.case.assertEqual(response.headers.get("Cache-Control"), "no-store")
        if response.status_code < 300:
            route = re.sub(r"/[0-9]+(?=/|$)", "/{activityId}", path.split("?")[0])
            self.case.stack.covered.add(f"{method} /api/{route}")
        if response.status_code == 204:
            self.case.assertEqual(response.content, b"")
            return None
        self.case.assertEqual(response.headers["Content-Type"].split(";")[0], "application/json")
        data = response.json()
        if response.status_code >= 400:
            self.case.assertEqual(set(data), {"code", "message", "fieldErrors", "details"})
            self.case.assertTrue(data["message"])
            if error:
                self.case.assertEqual(data["code"], error)
            if data["code"] == "INVALID_ARGUMENT":
                self.case.assertTrue(data["fieldErrors"])
            else:
                self.case.assertEqual(data["fieldErrors"], [])
            if data["code"] != "SCHEDULE_CONFLICT":
                self.case.assertIsNone(data["details"])
            else:
                self.case.assertTrue(data["details"]["conflicts"])
        return data

    def csrf(self):
        token = self("GET", "auth/csrf")["token"]
        self.case.assertTrue(token)
        self.session.headers["X-CSRF-TOKEN"] = token
        return token

    def login(self, username, password):
        old_token = self.csrf()
        old_session = self.session.cookies["JSESSIONID"]
        self.profile = self("POST", "auth/login", dict(username=username, password=password))
        self.case.assertNotEqual(old_session, self.session.cookies["JSESSIONID"])
        self.case.assertNotEqual(old_token, self.csrf())
        return self


class ApiTest(unittest.TestCase):
    def setUp(self):
        self.stack.reset()
        self.student = self.login()

    def login(self, name="demo_student_1", password="demo-only-1!"):
        return Client(self).login(name, password)

    def admin(self):
        return self.login("demo_admin", "demo-admin-1!")

    def create(self, admin, data, publish=True):
        draft = admin("POST", ADMIN, data, 201)
        self.assertEqual(draft["publicationStatus"], "DRAFT")
        self.assertEqual(draft["registrationCount"], 0)
        if publish:
            self.publish(admin, draft["id"], "PUBLISHED")
        return draft["id"]

    def publish(self, admin, key, state):
        item = admin("PUT", f"{ADMIN}/{key}/publication-status", {"publicationStatus": state})
        self.assertEqual(item["publicationStatus"], state)

    def roster(self, admin, key):
        result = admin("GET", f"{ADMIN}/{key}/registrations")
        self.assertEqual(result["activityId"], key)
        self.assertEqual(result["registrationCount"], len(result["items"]))
        return result["items"]
