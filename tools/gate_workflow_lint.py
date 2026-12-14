#!/usr/bin/env python3
"""Check every workflow the way GitHub reads it, not the way PyYAML does.

2026-12-14 (measured): judge.yml and fast-lane.yml produced runs with
{"total_count":0,"jobs":[]} - fourteen runs that failed to start, not runs that failed to
measure. GitHub rejected the workflow file itself. yaml.safe_load accepts both defects:
a duplicate mapping key, and a `with:` hanging under a step that already has `run:`.

Two checks, each naming file and line:
  dupkey  a mapping key defined twice in the same mapping
  stepkey a step whose keys GitHub will not accept (with/uses on a run step, unknown keys)
"""
import sys
import glob

try:
    import yaml
except ImportError:
    print("need pyyaml", file=sys.stderr)
    raise SystemExit(2)

STEP_KEYS = {
    "id", "name", "if", "uses", "run", "with", "env", "shell",
    "working-directory", "continue-on-error", "timeout-minutes",
}


class DupKeyLoader(yaml.SafeLoader):
    pass


def _construct_mapping(loader, node, deep=False):
    seen = set()
    for key_node, _ in node.value:
        key = loader.construct_object(key_node, deep=deep)
        if key in seen:
            raise yaml.YAMLError(
                "duplicate key %r at line %d" % (key, key_node.start_mark.line + 1))
        seen.add(key)
    return yaml.SafeLoader.construct_mapping(loader, node, deep=deep)


DupKeyLoader.add_constructor(
    yaml.resolver.BaseResolver.DEFAULT_MAPPING_TAG, _construct_mapping)


def check(path):
    problems = []
    try:
        doc = yaml.load(open(path, encoding="utf-8").read(), Loader=DupKeyLoader)
    except yaml.YAMLError as e:
        problems.append("dupkey %s: %s" % (path, str(e).replace("\n", " ")[:160]))
        return problems
    if not isinstance(doc, dict):
        return problems
    jobs = doc.get("jobs") or {}
    if not isinstance(jobs, dict):
        return problems
    for jname, job in jobs.items():
        if not isinstance(job, dict):
            continue
        for step in job.get("steps") or []:
            if not isinstance(step, dict):
                continue
            has_run = "run" in step
            has_uses = "uses" in step
            if has_run and "with" in step:
                problems.append(
                    "stepkey %s job=%s step=%r: `with:` on a step that has `run:` - "
                    "GitHub rejects the whole file (unexpected key \"with\" for step to run shell command)"
                    % (path, jname, step.get("name", step.get("id", "?"))))
            if has_run and has_uses:
                problems.append(
                    "stepkey %s job=%s step=%r: both `run:` and `uses:`"
                    % (path, jname, step.get("name", step.get("id", "?"))))
            for k in step:
                if k not in STEP_KEYS:
                    problems.append(
                        "stepkey %s job=%s step=%r: unknown step key %r"
                        % (path, jname, step.get("name", step.get("id", "?")), k))
    return problems


def main(argv):
    root = argv[1] if len(argv) > 1 else "."
    files = sorted(glob.glob(root + "/.github/workflows/*.yml"))
    bad = 0
    for f in files:
        for p in check(f):
            print(p)
            bad += 1
    print("WORKFLOW_LINT files=%d problems=%d" % (len(files), bad))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
