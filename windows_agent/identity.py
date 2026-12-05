"""Local per-backend agent credentials. No automatic re-registration on failure."""
import hashlib
import json
import os
from pathlib import Path
from uuid import UUID


def registration_for(client, base, name, platform):
    directory = Path.home() / '.janus' / 'devices'
    directory.mkdir(parents=True, exist_ok=True, mode=0o700)
    directory.chmod(0o700)
    key = hashlib.sha256(f'{base}|{platform}'.encode()).hexdigest()[:24]
    path = directory / (key + '.json')
    if path.exists():
        if path.is_symlink(): raise ValueError('Unsafe identity file')
        path.chmod(0o600)
        data = json.loads(path.read_text())
        UUID(data['device_id'])
        if data['platform'] != platform or len(data['device_token']) < 24:
            raise ValueError('Invalid device identity')
        return data
    response = client.post('/devices/register', json={'name': name, 'platform': platform})
    response.raise_for_status()
    data = response.json()
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW, 0o600)
    with os.fdopen(fd, 'w') as out:
        json.dump(data, out)
    return data
