"""Evaluates the job conditions of release-gce.yml, for release-workflow.bats.

GitHub's expressions here use only ==, !=, &&, || and parentheses, which map onto Python. A value
that an event does not have is empty, as on GitHub. Reads one JSON object with the contexts from
standard input, and prints the jobs that would start, in order, or "none".
"""

import json
import re
import sys


class Context:
    def __init__(self, values):
        self.values = values

    def __getattr__(self, name):
        value = self.values.get(name) if isinstance(self.values, dict) else None
        return Context(value) if value is None or isinstance(value, dict) else value

    def __eq__(self, other):
        return self.values == other or (self.values is None and other == "")


text = open(sys.argv[1], encoding="utf-8").read()
contexts = json.load(sys.stdin)
started = set()
order = []
for match in re.finditer(r"^  (\w+):\n((?:    .*\n|\n)+)", text.split("\njobs:\n")[1], re.M):
    job, body = match.groups()
    needs = re.search(r"^    needs: \[?([\w, ]+)\]?$", body, re.M)
    names = [name.strip() for name in needs.group(1).split(",")] if needs else []
    condition = re.search(r"^    if: >-\n((?:      .*\n)+)|^    if: (.+)$", body, re.M)
    if condition is None:
        allowed = True
    else:
        expression = (condition.group(1) or condition.group(2)).strip()
        if not re.fullmatch(r"[\w\s.'/=!&|()-]+", expression):
            sys.exit(f"{job}: this test cannot evaluate its condition")
        expression = re.sub(r"\s+", " ", expression).replace("&&", " and ").replace("||", " or ")
        scope = {name: Context(contexts.get(name)) for name in ("github", "vars", "inputs", "needs")}
        allowed = bool(eval(expression, {"__builtins__": {}}, scope))  # noqa: S307
    # A job whose need was skipped is skipped too.
    if allowed and all(name in started for name in names):
        started.add(job)
        order.append(job)
print(" ".join(order) or "none")
