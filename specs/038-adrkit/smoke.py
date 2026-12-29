"""Run from the repo root: nix develop -c python3 specs/038-adrkit/smoke.py"""

import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile


scripts = Path('.specify/scripts/adrkit').resolve()
corpus = Path('docs/adr')
env = {k: v for k, v in os.environ.items() if not k.startswith('ADRKIT_')}
env.update(ADRKIT_CLI=shutil.which('adr'), SPECIFY_FEATURE_DIRECTORY='specs/038-adrkit')


def run(*args, cwd=None):
    return subprocess.check_output(args, env=env, text=True, cwd=cwd)


for page in corpus.glob('*.md'):
    for link in re.findall(r'\]\(([^)]+)\)', page.read_text()):
        if not link.startswith(('https:', 'http:', '#')):
            assert (page.parent / link.split('#')[0]).exists(), (page, link)

lint = json.loads(run('adr', 'lint', '--json'))
assert lint['checked'] >= 7 and not lint['findings'], lint
assert 'items' in json.loads(run('sh', scripts / 'context.sh'))
base = 'app/src/main/java/dev/aldoborrero/peke/'
paths = ['app/build.gradle.kts', 'AGENTS.md', 'app/src/main/AndroidManifest.xml',
         base + 'kids/gate/ParentLockService.kt', base + 'kids/ui/rules/KidRulesViewModel.kt']
context = json.loads(run('sh', scripts / 'context.sh', *paths))
marker, report = run('sh', scripts / 'check.sh', *paths).split('\n', 1)
assert marker == '==> adrkit:check'
assert json.loads(report)['governedBy'] == context['governedBy']
ids = {item['recordId'] for item in context['governedBy']}
assert {f'{i:04}' for i in range(1, 8)} <= ids, ids

# Isolate even the working directory so a default-path write cannot touch real ADRs.
with tempfile.TemporaryDirectory() as tmp:
    sandbox = Path(tmp).resolve()
    target = sandbox / 'records'
    target.mkdir()
    env.update(ADRKIT_DIR=str(target), ADRKIT_FEATURE_DIR=str(sandbox))
    (sandbox / 'plan.md').write_text('# Disposable smoke fixture\n')
    draft = json.loads(run('sh', scripts / 'draft.sh', 'Smoke fixture', cwd=sandbox))
    record = (sandbox / draft['path']).resolve()
    assert record.parent == target and list(target.iterdir()) == [record]
    assert 'status: draft' in record.read_text()
    assert json.loads(run('adr', 'lint', '--dir', target, '--json'))['checked'] == 1

print('ADR links, lint, queue, context, plan check and isolated draft passed.')
