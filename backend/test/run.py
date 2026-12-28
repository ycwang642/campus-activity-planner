"""Run the HTTP suite against a packaged backend and a disposable MySQL 8 server."""
import os
from pathlib import Path
import re
import secrets
import shutil
import socket
import subprocess
import tempfile
import time
import unittest
from contextlib import ExitStack, contextmanager

from support import ApiTest

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
MYSQL_BIN = Path(os.environ.get("MYSQL_BIN", r"C:\Program Files\MySQL\MySQL Server 8.0\bin"))


def executable(name):
    path = shutil.which(name, path=str(MYSQL_BIN)) or shutil.which(name)
    if not path:
        raise RuntimeError(f"Cannot find {name}. Set MYSQL_BIN to the MySQL bin directory.")
    return path


def java_binary():
    # On Windows the Oracle javapath launcher can leave its JVM running after termination.
    settings = subprocess.check_output(["java", "-XshowSettings:properties", "-version"],
                                       stderr=subprocess.STDOUT, text=True, errors="replace")
    home = re.search(r"java.home = (.+)", settings).group(1).strip()
    return Path(home) / "bin" / ("java.exe" if os.name == "nt" else "java")


def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


@contextmanager
def server(command, port, directory, **kwargs):
    with tempfile.TemporaryFile() as log:
        proc = subprocess.Popen(command, cwd=directory, stdout=log, stderr=subprocess.STDOUT, **kwargs)
        try:
            deadline = time.monotonic() + 90
            while proc.poll() is None and time.monotonic() < deadline:
                try:
                    with socket.create_connection(("127.0.0.1", port), timeout=1):
                        break
                except OSError:
                    time.sleep(0.15)
            else:
                log.seek(0)
                raise RuntimeError(log.read().decode("utf-8", errors="replace")[-4000:])
            yield proc
        finally:
            if proc.poll() is None:
                proc.terminate()
                try:
                    proc.wait(timeout=15)
                except subprocess.TimeoutExpired:
                    proc.kill()
                    proc.wait()


class TestStack:
    def __init__(self, directory):
        self.directory = directory
        jars = list((ROOT / "backend/target").glob("campus-activity-planner-*.jar"))
        if len(jars) != 1:
            raise RuntimeError("Expected a single application JAR. Run mvn -f backend/pom.xml clean package.")
        self.jar = jars[0]
        self.covered = set()
        self.java = java_binary()
        self.password = secrets.token_hex(24)
        self.db_port = free_port()
        self.mysql = [executable("mysql"), "--no-defaults", "-h127.0.0.1", "-P", str(self.db_port),
                      "-uroot", "--default-character-set=utf8mb4", "planner_test"]
        self.init_sql = (ROOT / "database/init.sql").read_bytes()
        self.app = ExitStack()

    @contextmanager
    def database(self):
        init = self.directory / "init.sql"
        init.write_text(f"ALTER USER 'root'@'localhost' IDENTIFIED BY '{self.password}';\n"
                        "CREATE DATABASE planner_test CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;\n")
        args = [executable("mysqld"), "--no-defaults", f"--datadir={self.directory / 'data'}", "--console"]
        if os.name == "nt":
            args.append("--no-monitor")
        subprocess.run([*args, "--initialize-insecure"], cwd=self.directory, check=True)
        with server([*args, "--mysqlx=OFF", "--bind-address=127.0.0.1", f"--port={self.db_port}",
                     f"--init-file={init}"], self.db_port, self.directory) as database:
            try:
                self.sql(self.init_sql)
                yield
            finally:
                self.sql(b"SHUTDOWN;")
                database.wait(timeout=20)

    def sql(self, script):
        subprocess.run(self.mysql, input=script, check=True, env=dict(os.environ, MYSQL_PWD=self.password))

    def reset(self):
        # Only the temporary server is reachable with this random password.
        self.sql(b"""
            DELETE FROM user_activity;
            DELETE FROM user_activity_views;
            DELETE FROM user_activity_favorites;
            DELETE FROM activities;
            DELETE FROM users;
        """ + self.init_sql)

    def restart(self):
        self.app.close()
        port = free_port()
        self.url = f"http://127.0.0.1:{port}/api/"
        env = {k: v for k, v in os.environ.items() if not k.upper().startswith("SPRING_")}
        env.update(SPRING_DATASOURCE_USERNAME="root", SPRING_DATASOURCE_PASSWORD=self.password,
                   SPRING_DATASOURCE_URL=f"jdbc:mysql://127.0.0.1:{self.db_port}/planner_test"
                                         "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true")
        self.app.enter_context(server(
            [self.java, "-jar", self.jar, "--server.address=127.0.0.1", f"--server.port={port}"],
            port, self.directory, env=env))


if __name__ == "__main__":
    with tempfile.TemporaryDirectory(prefix="planner-test-") as tmp:
        stack = TestStack(Path(tmp))
        ApiTest.stack = stack
        with stack.database(), stack.app:
            stack.restart()
            suite = unittest.defaultTestLoader.discover(str(HERE))
            result = unittest.TextTestRunner(verbosity=2).run(suite)
    doc = (ROOT / "docs/api.md").read_text(encoding="utf-8")
    routes = set(re.findall(r"^### `([A-Z]+ /api/[^`]+)`", doc, re.MULTILINE))
    missing = routes - stack.covered
    print(f"Documented endpoints with successful requests: {len(routes - missing)}/{len(routes)}")
    for route in sorted(missing):
        print("Missing:", route)
    raise SystemExit(0 if result.wasSuccessful() and routes and not missing else 1)
