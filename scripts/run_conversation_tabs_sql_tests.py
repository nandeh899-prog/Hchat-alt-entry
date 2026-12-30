"""Execute production-generated PRIVATE tab SQL against synthetic SQLite data only."""
import os
from pathlib import Path
import sqlite3
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
if len(sys.argv) == 3 and sys.argv[1] == "--from-log":
    output = Path(sys.argv[2]).read_text()
else:
    env = dict(os.environ, AEONLAB_SQL_FIXTURES="1")
    result = subprocess.run(
        ["node", "scripts/run_conversation_tabs_tests.cjs"],
        cwd=root, env=env, capture_output=True, text=True, timeout=90)
    if result.returncode:
        print(result.stdout)
        print(result.stderr, file=sys.stderr)
        raise SystemExit(result.returncode)
    output = result.stdout
queries = [
    line[line.index("SELECT "):]
    for line in output.splitlines()
    if line.startswith("PRIVATE_SQL_FIXTURE")
]
assert len(queries) == 7, f"Expected 7 production SQL fixtures, got {len(queries)}"
db = sqlite3.connect(":memory:")
db.executescript("""
CREATE TABLE rconversation (
 username TEXT PRIMARY KEY, parentRef TEXT, conversationTime INTEGER,
 unReadCount INTEGER DEFAULT 0, unReadMuteCount INTEGER DEFAULT 0, flag INTEGER DEFAULT 0
);
CREATE TABLE rcontact (username TEXT PRIMARY KEY, verifyFlag INTEGER);
""")
rows = [
    ("alice", None, 100, 0),
    ("wxid_bob", "message_fold", 90, 0),
    ("missing_contact", None, 80, None),
    ("_flag", None, 70, None),
    ("virtual_fold_child", "wxid_hchat_group_demo", 60, 0),
    ("room@chatroom", None, 50, 0),
    ("room@im.chatroom", None, 40, 0),
    ("gh_service", None, 30, 0),
    ("verified", None, 20, 24),
    ("weixin", None, 10, 56),
    ("officialaccounts", None, 9, 0),
    ("wxid_hchat_group_demo", None, 8, 0),
    ("unrelated_folder", "another_folder", 7, 0),
]
db.executemany(
    "INSERT INTO rconversation(username,parentRef,conversationTime) VALUES(?,?,?)",
    [(u, p, t) for u, p, t, f in rows])
db.executemany(
    "INSERT INTO rcontact(username,verifyFlag) VALUES(?,?)",
    [(u, f) for u, p, t, f in rows if u != "missing_contact"])
expected = ["alice", "wxid_bob", "missing_contact", "_flag", "virtual_fold_child"]
db.execute("UPDATE rconversation SET flag=conversationTime")
before = db.execute("SELECT * FROM rconversation ORDER BY username").fetchall()
for index, query in enumerate(queries, 1):
    actual = [row[0] for row in db.execute(query)]
    assert actual == expected, (index, actual, expected)
assert db.execute("SELECT * FROM rconversation ORDER BY username").fetchall() == before
print("ConversationTabs SQLite: 7 production queries passed (4 with 8.0.49 native structure); synthetic rows unchanged")
