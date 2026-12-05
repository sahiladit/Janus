"""Backend discovery API uses trusted, built-in capability definitions."""
from shared.capabilities import REGISTRY, get_capability


def list_capabilities(platform):
    return list(REGISTRY.get(platform, {}).values())
