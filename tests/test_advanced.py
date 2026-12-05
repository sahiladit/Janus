import hashlib
import sqlite3
from unittest.mock import patch, Mock
from uuid import uuid4

import pytest
from fastapi.testclient import TestClient
from backend.app.main import create_app
from backend.app.intelligence import device_chat
from shared.capabilities import ADVANCED_ACTIONS
from mac_tools import advanced
from mac_agent import execute
from windows_agent.identity import registration_for

KEY = 'test-only-key-at-least-24-characters'
HEADERS = {'Authorization': 'Bearer ' + KEY}


def test_parameterized_chat_requires_permission_and_dispatches_exact_content(tmp_path, monkeypatch):
    text = 'Hello\n"quoted"; do shell script "ignored"'
    async def reply(*args):
        return {'reply':'Review the document', 'title':'Writing', 'controls':[], 'proposals':[
            {'capability':'write_document','parameters':{'text':text}}]}
    monkeypatch.setattr(device_chat, 'groq_reply', reply)
    path = tmp_path/'advanced.db'
    with TestClient(create_app(f'sqlite:///{path}',KEY)) as c:
        d=c.post('/devices/register',headers=HEADERS,json={'name':'Mac','platform':'macos-test'}).json(); did=d['device_id']
        body={'device_id':did,'messages':[{'role':'user','content':'Write a letter'}]}
        cmd={'device_id':did,'action':'write_document','parameters':{'text':text}}
        with c.websocket_connect('/ws/device/'+did,headers={'Authorization':'Bearer '+d['device_token']}) as ws:
            ws.receive_json()
            assert c.post('/intelligence/chat',headers=HEADERS,json=body).status_code==502
            assert c.post('/tasks',headers=HEADERS,json=cmd).status_code==403
            url=f'/devices/{did}/permissions/write_document'
            c.put(url,headers=HEADERS,json={'allowed':True})
            r=c.post('/intelligence/chat',headers=HEADERS,json=body)
            assert r.status_code==200
            assert r.json()['interface']['components'][0]['action']['parameters']=={'text':text}
            with sqlite3.connect(path) as db: assert db.execute('select count(*) from tasks').fetchone()[0]==0
            c.put(url,headers=HEADERS,json={'allowed':False})
            assert c.post('/tasks',headers=HEADERS,json=cmd).status_code==403
            c.put(url,headers=HEADERS,json={'allowed':True})
            assert c.post('/tasks',headers=HEADERS,json={**cmd,'parameters':{'text':text,'shell':'anything'}}).status_code==422
            r=c.post('/tasks',headers=HEADERS,json=cmd); assert r.status_code==202
            msg=ws.receive_json(); assert msg['parameters']=={'text':text}
            with patch('mac_agent.sys.platform','darwin'), patch('mac_tools.advanced.subprocess.run') as run:
                run.return_value.stdout='Document created'
                assert execute(msg)[0]=='completed'
                argv=run.call_args.args[0]
                assert argv[-1]==text and argv[2]==advanced.TEXTEDIT and text not in argv[2]


@pytest.mark.parametrize('params', [{'date':'2026-02-30','title':'Birthday'}, {'date':'17 Dec','title':'Birthday'}, {'date':'2026-12-17','title':'Birthday','recurring':True}])
def test_calendar_invalid(params):
    with patch('mac_agent.sys.platform','darwin'), patch('mac_tools.advanced.apple') as script:
        assert execute({'action':'create_calendar_event','parameters':params})[0]=='failed'
        script.assert_not_called()


def test_calendar_fixed_script(monkeypatch):
    monkeypatch.setenv('JANUS_CALENDAR_NAME','Janus')
    with patch('mac_agent.sys.platform','darwin'), patch('mac_tools.advanced.apple',return_value='uid-1') as script:
        assert execute({'action':'create_calendar_event','parameters':{'date':'2026-12-17','title':'Birthday'}})[0]=='completed'
        assert script.call_args.args==(advanced.CALENDAR,'Birthday','2026','12','17','Janus')


@pytest.mark.parametrize('path',['../outside.py','/tmp/test.py','.env','folder/../../bad.py','folder//bad.py'])
def test_path_validation(path):
    with pytest.raises(ValueError): ADVANCED_ACTIONS['write_project_file'].parameters.model_validate({'path':path,'text':'abc'})


def test_file_create_and_no_overwrite(tmp_path, monkeypatch):
    root=tmp_path/'workspace'; root.mkdir(); monkeypatch.setenv('JANUS_WORKSPACE_ROOT',str(root))
    assert advanced.execute('create_project_folder',{'path':'hello'})[0]=='completed'
    assert advanced.execute('write_project_file',{'path':'hello/main.py','text':'print(42)'})[0]=='completed'
    assert advanced.execute('write_project_file',{'path':'hello/main.py','text':'changed'})[0]=='failed'
    assert (root/'hello/main.py').read_text()=='print(42)'
    outside=tmp_path/'outside'; outside.mkdir(); (root/'link').symlink_to(outside,target_is_directory=True)
    assert advanced.execute('write_project_file',{'path':'link/a.py','text':'bad'})[0]=='failed'
    assert not (outside/'a.py').exists()
    assert advanced.execute('write_project_file',{'path':'hello/a.sh','text':'bad'})[0]=='failed'


def test_run_requires_local_hash_and_runs_real_python(tmp_path,monkeypatch):
    root=tmp_path/'workspace'; root.mkdir(); p=root/'main.py'; p.write_text('print("hello Janus")')
    monkeypatch.setenv('JANUS_WORKSPACE_ROOT',str(root)); monkeypatch.delenv('JANUS_RUN_FILE',raising=False)
    assert advanced.execute('run_python_project',{'path':'main.py'})[0]=='failed'
    monkeypatch.setenv('JANUS_RUN_FILE','main.py'); monkeypatch.setenv('JANUS_RUN_SHA256',hashlib.sha256(p.read_bytes()).hexdigest())
    result=advanced.execute('run_python_project',{'path':'main.py'}); assert result[0]=='completed' and 'hello Janus' in result[1]
    p.write_text('print("changed")'); assert advanced.execute('run_python_project',{'path':'main.py'})[0]=='failed'


def test_stable_identity(tmp_path,monkeypatch):
    monkeypatch.setattr('windows_agent.identity.Path.home',lambda:tmp_path)
    client=Mock(); data={'device_id':str(uuid4()),'platform':'macos-test','device_token':'x'*32}
    client.post.return_value.json.return_value=data
    first=registration_for(client,'http://127.0.0.1:8000','Mac','macos-test')
    second=registration_for(client,'http://127.0.0.1:8000','Mac','macos-test')
    assert first==second==data and client.post.call_count==1
    path=next((tmp_path/'.janus/devices').glob('*.json')); assert path.stat().st_mode & 0o777 == 0o600
