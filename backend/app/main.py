import hashlib
import os
import secrets
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from typing import Literal
from uuid import uuid4

from fastapi import Depends, FastAPI, Header, HTTPException, WebSocket, WebSocketDisconnect
from pydantic import BaseModel, Field, ValidationError
from sqlalchemy import Column, String, create_engine, select, update
from sqlalchemy.orm import declarative_base, sessionmaker

Base = declarative_base()


def now():
    return datetime.now(timezone.utc).isoformat()


def digest(token):
    return hashlib.sha256(token.encode()).hexdigest()


class Device(Base):
    __tablename__ = 'devices'
    id = Column(String, primary_key=True)
    name = Column(String, nullable=False)
    platform = Column(String, nullable=False)
    token_hash = Column(String, nullable=False)
    last_seen = Column(String, nullable=True)


class Task(Base):
    __tablename__ = 'tasks'
    id = Column(String, primary_key=True)
    device_id = Column(String, nullable=False, index=True)
    action = Column(String, nullable=False)
    application = Column(String, nullable=False)
    status = Column(String, nullable=False)
    result = Column(String, nullable=True)
    created_at = Column(String, nullable=False)


class Register(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    platform: Literal['windows-simulator'] = 'windows-simulator'


class Parameters(BaseModel):
    application: Literal['notepad']


class Command(BaseModel):
    device_id: str
    action: Literal['open_application']
    parameters: Parameters


class AgentMessage(BaseModel):
    type: Literal['heartbeat', 'task_result']
    task_id: str | None = None
    status: Literal['completed', 'failed'] | None = None
    result: str | None = Field(default=None, max_length=1000)


def task_data(task):
    return {'task_id': task.id, 'device_id': task.device_id,
            'action': task.action, 'parameters': {'application': task.application},
            'status': task.status, 'result': task.result, 'created_at': task.created_at}


def create_app(database_url=None, api_key=None):
    engine = create_engine(database_url or os.environ['DATABASE_URL'])
    Session = sessionmaker(bind=engine, expire_on_commit=False)
    key = api_key or os.environ['ONE_API_KEY']
    if len(key) < 24:
        raise ValueError('ONE_API_KEY must contain at least 24 characters')
    connections = {}

    @asynccontextmanager
    async def lifespan(app):
        Base.metadata.create_all(engine)
        with Session.begin() as db:
            db.execute(update(Task).where(Task.status == 'running').values(
                status='failed', result='Backend restarted; outcome unknown'))
        yield
        engine.dispose()

    app = FastAPI(title='Project ONE — Sprint 1', lifespan=lifespan)

    def authorize(authorization: str = Header(default='')):
        if not secrets.compare_digest(authorization.encode(), ('Bearer ' + key).encode()):
            raise HTTPException(401, 'Invalid operator key')

    @app.get('/health')
    def health():
        with Session() as db:
            db.execute(select(1))
        return {'status': 'ok', 'database': 'connected'}

    @app.post('/devices/register', dependencies=[Depends(authorize)], status_code=201)
    def register(body: Register):
        token = secrets.token_urlsafe(32)
        device = Device(id=str(uuid4()), name=body.name, platform=body.platform,
                        token_hash=digest(token))
        with Session.begin() as db:
            db.add(device)
        return {'device_id': device.id, 'device_token': token, 'platform': device.platform}

    @app.get('/devices', dependencies=[Depends(authorize)])
    async def devices():
        with Session() as db:
            return [{'device_id': d.id, 'name': d.name, 'platform': d.platform,
                     'online': d.id in connections, 'last_seen': d.last_seen}
                    for d in db.scalars(select(Device)).all()]

    @app.post('/tasks', dependencies=[Depends(authorize)], status_code=202)
    async def submit(body: Command):
        with Session.begin() as db:
            if not db.get(Device, body.device_id):
                raise HTTPException(404, 'Unknown device')
            socket = connections.get(body.device_id)
            if socket is None:
                raise HTTPException(409, 'Device offline; connect simulator first')
            task = Task(id=str(uuid4()), device_id=body.device_id, action=body.action,
                        application=body.parameters.application, status='running', created_at=now())
            db.add(task)
        payload = task_data(task)
        try:
            await socket.send_json({'type': 'task', **payload})
        except Exception:
            with Session.begin() as db:
                db.execute(update(Task).where(Task.id == task.id, Task.status == 'running')
                           .values(status='failed', result='Delivery failed; outcome unknown'))
            raise HTTPException(503, 'Device delivery failed')
        return payload

    @app.get('/tasks/{task_id}', dependencies=[Depends(authorize)])
    def get_task(task_id: str):
        with Session() as db:
            task = db.get(Task, task_id)
            if task is None:
                raise HTTPException(404, 'Unknown task')
            return task_data(task)

    @app.websocket('/ws/device/{device_id}')
    async def device_socket(socket: WebSocket, device_id: str):
        auth = socket.headers.get('authorization', '')
        with Session() as db:
            device = db.get(Device, device_id)
            if not device or not auth.startswith('Bearer ') or not secrets.compare_digest(
                device.token_hash, digest(auth[7:])
            ):
                await socket.close(code=1008)
                return
        if device_id in connections:
            await socket.close(code=1008)
            return
        connections[device_id] = socket
        try:
            await socket.accept()
            with Session.begin() as db:
                db.get(Device, device_id).last_seen = now()
            await socket.send_json({'type': 'connected', 'device_id': device_id})
            while True:
                try:
                    msg = AgentMessage.model_validate(await socket.receive_json())
                except (ValidationError, ValueError):
                    await socket.send_json({'type': 'error', 'message': 'Invalid message'})
                    continue
                with Session.begin() as db:
                    db.get(Device, device_id).last_seen = now()
                    if msg.type == 'task_result' and msg.task_id and msg.status and msg.result is not None:
                        db.execute(update(Task).where(Task.id == msg.task_id,
                            Task.device_id == device_id, Task.status == 'running').values(
                                status=msg.status, result=msg.result))
        except WebSocketDisconnect:
            pass
        finally:
            connections.pop(device_id, None)
            with Session.begin() as db:
                db.execute(update(Task).where(Task.device_id == device_id,
                    Task.status == 'running').values(status='failed',
                    result='Device disconnected; outcome unknown'))
    return app
