"""Read-only device evidence for the explicitly requested two-phone test."""
import hashlib
import json
import os
from pathlib import Path
import sqlite3
import subprocess
import sys
import tempfile
import time

ADB = str(Path(os.environ['LOCALAPPDATA']) / 'Android/Sdk/platform-tools/adb.exe')
PACKAGE = 'th.ac.rmutt.sosapppro'
DEVICES = ['RF8N20KPZXN', '15728100670086M']
ROOT = Path(__file__).parent

def adb(serial, *args):
    return subprocess.check_output([ADB, '-s', serial, *args], stderr=subprocess.DEVNULL)

def state(serial, legacy_only=False):
    result = []
    names = adb(serial, 'shell', 'run-as', PACKAGE, 'ls', 'databases').decode().split()
    with tempfile.TemporaryDirectory(prefix='sos-physical-') as temp:
        for name in names:
            if not name.endswith('.db'):
                continue
            if legacy_only and name != 'sosapp.db':
                continue
            for suffix in ['', '-wal']:
                if name + suffix in names:
                    Path(temp, name + suffix).write_bytes(adb(serial, 'exec-out', 'run-as', PACKAGE, 'cat', 'databases/' + name + suffix))
            db = sqlite3.connect(str(Path(temp, name)))
            db.row_factory = sqlite3.Row
            rooms = [dict(row) for row in db.execute('select * from direct_rooms')]
            messages = [dict(row) for row in db.execute("select id,peerNodeId,text,mine,delivered,payload from direct_messages where text like 'OFFLINE-TEST-%'")]
            for message in messages:
                packet = json.loads(message.pop('payload'))
                body = packet['body']
                message['sender'] = body['sender']
                message['createdAt'] = body['createdAt']
                if body['type'] == 'MEDIA':
                    message['media'] = json.loads(body['text'])
                    namespace = 'legacy' if name == 'sosapp.db' else name[4:-3]
                    remote = f'files/chat_uploads/{namespace}/direct/{message["id"]}.bin'
                    try:
                        data = adb(serial, 'exec-out', 'run-as', PACKAGE, 'cat', remote)
                        # Some OEM adb exec-out calls return cat's error on stdout with exit 0.
                        digest = hashlib.sha256(data).hexdigest()
                        valid = len(data) == message['media']['bytes'] and digest == message['media']['sha256']
                        message['fileBytes'] = len(data) if valid else None
                        message['fileSha256'] = digest if valid else None
                    except subprocess.CalledProcessError:
                        message['fileBytes'] = None
            if rooms or messages:
                result.append({'database': name, 'rooms': rooms, 'testMessages': messages})
            db.close()
    return {'serial': serial, 'observedAt': time.time(), 'databases': result}

if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    if sys.argv[1:2] == ['send']:
        serial, x, y, label = sys.argv[2:]
        started = time.monotonic()
        adb(serial, 'shell', 'input', 'tap', x, y)
        samples = []
        while time.monotonic() - started < 120:
            devices = [state(s, legacy_only=True) for s in DEVICES]
            elapsed = round(time.monotonic() - started, 3)
            messages = [m for d in devices for db in d['databases'] for m in db['testMessages'] if m['text'] == label]
            samples.append({'elapsedSeconds': elapsed, 'messages': messages})
            print(json.dumps({'elapsedSeconds': elapsed, 'messages': [{'mine': m['mine'], 'delivered': m['delivered'], 'bytes': m.get('fileBytes')} for m in messages]}), flush=True)
            if len(messages) == 2 and all(m['delivered'] and m.get('fileBytes') for m in messages):
                assert messages[0]['fileSha256'] == messages[1]['fileSha256']
                break
            time.sleep(1)
        (ROOT / (label + '.json')).write_text(json.dumps({'label': label, 'sender': serial, 'samples': samples}, ensure_ascii=False, indent=2), encoding='utf-8')
        if len(messages) != 2 or not all(m['delivered'] for m in messages):
            raise SystemExit('NOT DELIVERED')
    elif sys.argv[1:] == ['fixture']:
        from PIL import Image, ImageDraw
        import random
        rng = random.Random(7)
        im = Image.frombytes('RGB', (2048, 1536), rng.randbytes(2048 * 1536 * 3))
        draw = ImageDraw.Draw(im)
        draw.rectangle((180, 500, 1868, 1000), fill='#FFFFFF')
        draw.text((300, 700), 'SOSAppPro OFFLINE PHOTO TEST - 2048 x 1536', fill='#152B3A', font_size=55)
        target = ROOT / 'offline-test-2048.jpg'
        im.save(target, quality=95)
        print(json.dumps({'file': str(target), 'bytes': target.stat().st_size}))
    else:
        print(json.dumps([state(s) for s in (sys.argv[1:] or DEVICES)], ensure_ascii=False, indent=2))
