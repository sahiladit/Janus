import hashlib
import os
import secrets
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from typing import Literal
from uuid import uuid4

from fastapi import Depends, FastAPI, Header, HTTPException, WebSocket, WebSocketDisconnect
from pydantic import BaseModel, ConfigDict, Field, ValidationError
from backend.app.capabilities.registry import get_capability, list_capabilities
from backend.app.permissions.policy import build_permission_model, is_allowed
from backend.app.ui_engine.templates import build_interface
from backend.app.intelligence.planner import cloud_plan, control_catalog, render_plan, PlannerError, Plan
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


Permission = build_permission_model(Base)


class Register(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    platform: Literal['windows-simulator', 'macos-test'] = 'windows-simulator'


class Command(BaseModel):
    model_config = ConfigDict(extra='forbid', strict=True)
    device_id: str = Field(min_length=1, max_length=100)
    action: str = Field(min_length=1, max_length=100)
    parameters: dict


class Prompt(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    device_id: str = Field(min_length=1, max_length=100)
    prompt: str = Field(min_length=1, max_length=1000)


class PermissionUpdate(BaseModel):
    model_config = ConfigDict(extra='forbid', strict=True)
    allowed: bool


class AgentMessage(BaseModel):
    type: Literal['heartbeat', 'task_result']
    task_id: str | None = None
    status: Literal['completed', 'failed'] | None = None
    result: str | None = Field(default=None, max_length=1000)


def task_data(task):
    return {'task_id': task.id, 'device_id': task.device_id,
            'action': task.action, 'parameters': {'application': task.application} if task.action == 'open_application' else {},
            'status': task.status, 'result': task.result, 'created_at': task.created_at}


def create_app(database_url=None, api_key=None, planner=None):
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

    app = FastAPI(title='Janus — Sprint 6B', lifespan=lifespan)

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

    @app.get('/devices/{device_id}/capabilities', dependencies=[Depends(authorize)])
    async def capabilities(device_id: str):
        with Session() as db:
            device = db.get(Device, device_id)
            if device is None:
                raise HTTPException(404, 'Unknown device')
            return {'device_id': device.id, 'online': device.id in connections,
                    'capabilities': [{**cap.descriptor(), 'allowed': is_allowed(db, Permission, device.id, cap)}
                                     for cap in list_capabilities(device.platform)]}

    @app.get('/devices/{device_id}/interface', dependencies=[Depends(authorize)])
    async def interface(device_id: str, mode: Literal['overview', 'launch', 'status'] = 'overview'):
        with Session() as db:
            device = db.get(Device, device_id)
            if device is None:
                raise HTTPException(404, 'Unknown device')
            return build_interface(device.id, mode, list_capabilities(device.platform))

    @app.post('/intelligence/plan', dependencies=[Depends(authorize)])
    async def plan_prompt(body: Prompt):
        if not body.prompt.strip():
            raise HTTPException(422, 'Prompt cannot be blank')
        with Session() as db:
            device = db.get(Device, body.device_id)
            if device is None:
                raise HTTPException(404, 'Unknown device')
            if device.id not in connections:
                raise HTTPException(409, 'Device offline; start the agent and refresh')
            platform = device.platform
            catalog = control_catalog([{**cap.descriptor(),
                'allowed': is_allowed(db, Permission, device.id, cap)}
                for cap in list_capabilities(platform)])
        # No database session, credentials, device identifiers, or task history sent to provider.
        try:
            result = await (planner or cloud_plan)(body.prompt.strip(), platform, catalog)
            result = Plan.model_validate(result)
            # Revalidate current permission state after cloud latency; never execute here.
            with Session() as db:
                if body.device_id not in connections:
                    raise HTTPException(409, 'Device disconnected during planning')
                current = control_catalog([{**cap.descriptor(),
                    'allowed': is_allowed(db, Permission, body.device_id, cap)}
                    for cap in list_capabilities(platform)])
            return render_plan(result, body.device_id, {c: node for c, node in current.items() if c in catalog})
        except PlannerError as exc:
            raise HTTPException(exc.status, exc.detail) from None
        except ValidationError:
            raise HTTPException(502, 'Cloud AI returned an invalid plan') from None

    @app.put('/devices/{device_id}/permissions/{action}', dependencies=[Depends(authorize)])
    def set_permission(device_id: str, action: str, body: PermissionUpdate):
        with Session.begin() as db:
            device = db.get(Device, device_id)
            if device is None:
                raise HTTPException(404, 'Unknown device')
            cap = get_capability(device.platform, action)
            if cap is None:
                raise HTTPException(404, 'Unknown capability for this device')
            rule = db.get(Permission, (device_id, action))
            if rule is None:
                db.add(Permission(device_id=device_id, action=action, allowed=body.allowed))
            else:
                rule.allowed = body.allowed
        return {'device_id': device_id, 'action': action, 'allowed': body.allowed}

    @app.post('/tasks', dependencies=[Depends(authorize)], status_code=202)
    async def submit(body: Command):
        with Session.begin() as db:
            device = db.get(Device, body.device_id)
            if not device:
                raise HTTPException(404, 'Unknown device')
            capability = get_capability(device.platform, body.action)
            if capability is None:
                raise HTTPException(422, 'Capability not supported by this device')
            try:
                parameters = capability.parameters.model_validate(body.parameters).model_dump()
            except ValidationError:
                raise HTTPException(422, 'Invalid capability parameters')
            if not is_allowed(db, Permission, device.id, capability):
                raise HTTPException(403, 'Capability denied by device policy')
            socket = connections.get(body.device_id)
            if socket is None:
                raise HTTPException(409, 'Device offline; connect simulator first')
            task = Task(id=str(uuid4()), device_id=body.device_id, action=body.action,
                        application=parameters.get('application', ''), status='running', created_at=now())
            db.add(task)
        payload = {**task_data(task), 'parameters': parameters}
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
    from backend.app.intelligence.device_chat import install_device_chat
    install_device_chat(app, Session, Device, Permission, connections, authorize)
    return app
