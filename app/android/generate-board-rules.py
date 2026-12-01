"""Generate Java constants from the board rules shared by all app targets."""

import json
from pathlib import Path
import sys


def java_value(value):
    if isinstance(value, list):
        return "{" + ", ".join(java_value(entry) for entry in value) + "}"
    return f"{value}f" if isinstance(value, float) else str(value)


source, destination = map(Path, sys.argv[1:])
rules = json.loads(source.read_text(encoding="utf-8"))
fields = []
for key, value in rules.items():
    if isinstance(value, list):
        value_type = "float[][]" if isinstance(value[0], list) else "float[]"
    else:
        value_type = "float" if isinstance(value, float) else "int"
    fields.append(f"    static final {value_type} {key.upper()} = {java_value(value)};")

destination.write_text(
    "package com.fittingroom.android;\n\n"
    "final class BoardRules {\n"
    + "\n".join(fields)
    + "\n\n    private BoardRules() {}\n}\n",
    encoding="utf-8",
)
