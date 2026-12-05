"""Per-device operator policy; missing rules use the capability's default."""
from sqlalchemy import Column, Boolean, String, ForeignKey


def build_permission_model(base):
    class Permission(base):
        __tablename__ = 'device_permissions'
        device_id = Column(String, ForeignKey('devices.id'), primary_key=True)
        action = Column(String, primary_key=True)
        allowed = Column(Boolean, nullable=False)
    return Permission


def is_allowed(db, model, device_id, capability):
    rule = db.get(model, (device_id, capability.action))
    return capability.default_allowed if rule is None else rule.allowed
