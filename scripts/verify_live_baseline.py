import hashlib,json
from pathlib import Path
root=Path(__file__).resolve().parents[1]
baseline=json.loads((root/'docs/live-core-baseline.json').read_text(encoding='utf-8'))['files']
source=root/'app/src/main/java/com/citywalk/app'
changed=[name for name,h in baseline.items() if not (source/name).exists() or hashlib.sha256((source/name).read_bytes()).hexdigest()!=h]
if changed:raise SystemExit('LIVE baseline mismatch: '+', '.join(changed))
print(f'PASS: {len(baseline)} LIVE/core files unchanged')
