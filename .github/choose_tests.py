#!/usr/bin/env python3
"""Decides which setups the game tests play, and whether main needs the tests at all. CONTRIBUTING.md explains it.

In doubt, everything is played: a file that this list does not know counts for every setup.
With the name of a workflow and of its checks, it only says whether main had them already: "done=true".
"""
import json
import os
import subprocess
import sys

VERSIONS = {'26.4.1': 'mc26/', '1.21.11': 'mc1.21.11/'}
# What nearly everybody plays with. A normal pull request only gets these.
SHORT = ['26.4.1-sodium', '1.21.11-vulkanmod']
ALL = ['26.4.1-plain', '26.4.1-sodium', '26.4.1-iris',
       '1.21.11-plain', '1.21.11-sodium', '1.21.11-vulkanmod', '1.21.11-iris', '1.21.11-beryl']
# A shader mod is tested next to the mods of another setup.
NEXT_TO = {'26.4.1-iris': '26.4.1-sodium', '1.21.11-iris': '1.21.11-sodium', '1.21.11-beryl': '1.21.11-vulkanmod'}
# No file in these folders gets into the game or its tests. The packet test has a workflow of its own.
OUTSIDE = ('benchmark/', 'tools/', 'packet-test/')


def setups(files, everything):
    """The setups that a change to these files can affect."""
    versions = set()
    for file in files:
        if file.startswith(OUTSIDE) or file.endswith('.md'):
            continue
        own = [version for version, folder in VERSIONS.items() if file.startswith(folder)]
        versions.update(own or VERSIONS)
    return [s for s in (ALL if everything else SHORT) if s.split('-')[0] in versions]


def job(setup):
    version, renderer = setup.split('-')
    return {'setup': setup, 'project': VERSIONS[version].strip('/'), 'renderer': renderer.replace('plain', ''),
            'next_to': NEXT_TO.get(setup, setup)}


def git(*args):
    return subprocess.run(['git', *args], check=True, capture_output=True, text=True).stdout.strip()


def api(path):
    return json.loads(subprocess.run(['gh', 'api', path], check=True, capture_output=True, text=True).stdout)


def tested_before(workflow, *checks):
    """Whether this commit on main is exactly what already passed as a pull request."""
    if os.environ['GITHUB_EVENT_NAME'] != 'push':
        return False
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


def output(**values):
    with open(os.environ['GITHUB_OUTPUT'], 'a') as out:
        for name, value in values.items():
            print(name, value)
            print(f'{name}={value}', file=out)


def main():
    if len(sys.argv) > 1:
        return output(done=json.dumps(tested_before(*sys.argv[1:])))
    everything = True
    chosen = ALL
    if os.environ['GITHUB_EVENT_NAME'] == 'pull_request':
        with open(os.environ['GITHUB_EVENT_PATH']) as event:
            labels = json.load(event)['pull_request']['labels']
        everything = any(label['name'] == 'all-tests' for label in labels)
        # GitHub checks out the merge of main and the branch.
        chosen = setups(git('diff', '--name-only', '--no-renames', 'HEAD^1', 'HEAD').splitlines(), everything)
    elif tested_before('game-tests.yml', 'all game tests'):
        chosen = []
    output(setups=json.dumps([job(s) for s in chosen]), check='all game tests' if everything else 'short game tests (not enough to merge)')


if __name__ == '__main__':
    main()
