#!/usr/bin/env python3
"""tested_before.py <workflow> <check>...: whether this commit on main is exactly what already passed all these checks as a pull request.

In doubt it says no, and the tests run again.
"""
import json
import os
import subprocess
import sys


def git(*args):
    return subprocess.run(['git', *args], check=True, capture_output=True, text=True).stdout.strip()


def api(path):
    return json.loads(subprocess.run(['gh', 'api', path], check=True, capture_output=True, text=True).stdout)


def tested_before(workflow, *checks):
    parents = git('rev-list', '--parents', '-n1', 'HEAD').split()[1:]
    if len(parents) != 2:
        return False
    main, branch = parents
    # The branch had all of main, so that merging changed nothing.
    if git('merge-base', main, branch) != main or git('rev-parse', 'HEAD^{tree}') != git('rev-parse', branch + '^{tree}'):
        return False
    try:
        actions = f'repos/{os.environ["GITHUB_REPOSITORY"]}/actions'
        for run in api(f'{actions}/workflows/{workflow}/runs?event=pull_request&head_sha={branch}')['workflow_runs']:
            jobs = api(f'{actions}/runs/{run["id"]}/jobs?per_page=100')['jobs']
            if set(checks) <= {job['name'] for job in jobs if job['conclusion'] == 'success'}:
                print('Passed already:', run['html_url'])
                return True
    except (subprocess.CalledProcessError, KeyError, ValueError) as problem:
        print('Could not look for earlier tests, so they run again:', problem)
    return False


if __name__ == '__main__':
    done = json.dumps(tested_before(*sys.argv[1:]))
    print('Tested before:', done)
    with open(os.environ['GITHUB_OUTPUT'], 'a') as out:
        print(f'done={done}', file=out)
