#!/usr/bin/env python3
"""Validate spec/api/openapi.yaml. Needs: pip install openapi-spec-validator pyyaml"""
import pathlib, sys, yaml
from openapi_spec_validator import validate
p = pathlib.Path(__file__).resolve().parent.parent / "spec/api/openapi.yaml"
spec = yaml.safe_load(p.read_text(encoding="utf-8"))
validate(spec)
print(f"openapi valid: {spec['openapi']}, {len(spec['paths'])} paths")
