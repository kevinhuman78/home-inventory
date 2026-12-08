#!/usr/bin/env python3
"""Validate the bundled category-template catalogue.

Usage:
    python3 spec/validate_catalog.py spec/category-templates.v1.json
    python3 spec/validate_catalog.py --strict   # warnings also fail

Exit codes: 0 = pass (warnings allowed unless --strict), 1 = errors.

Checks cover everything that would break the app at load time (unknown
profiles, bad types, dangling showIf targets) or corrupt data later
(a template that resolves without replacement_value, a label claimed by
two templates at the same priority, misordered value bands).

No third-party dependencies, so it runs anywhere Python 3 does.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

FIELD_TYPES = {
    "text", "longtext", "int", "decimal", "money",
    "date", "bool", "choice", "size", "serial",
}
UNITS = {"in", "cm", "cu_ft", "l", "GB", "ct", "m", "W", "V", "Hz"}
PREFILLS = {"ocr", "model", "estimate", "none"}
SHOWIF_OPS = {"==", "!=", "in"}
GROUPS = {"furniture", "appliance", "electronics", "valuable", "other"}
# Every resolved template must end up with these, or totals and exports break.
REQUIRED_RESOLVED = ("replacement_value", "condition", "quantity")
ENVELOPE_KEYS = (
    "schemaVersion", "contentVersion", "currency",
    "conditionFactors", "profiles", "templates", "fallbackKey",
)
KEY_RE = re.compile(r"^[a-z][a-z0-9_]*$")
# Choice slugs are looser than keys: they may start with a digit ("4k", "2x3").
CHOICE_RE = re.compile(r"^[a-z0-9][a-z0-9_]*$")
SEMVER_RE = re.compile(r"^\d+\.\d+\.\d+$")
CURRENCY_RE = re.compile(r"^[A-Z]{3}$")


class Report:
    def __init__(self) -> None:
        self.errors: list[str] = []
        self.warnings: list[str] = []
        self.notices: list[str] = []

    def error(self, where: str, msg: str) -> None:
        self.errors.append(f"{where}: {msg}")

    def warn(self, where: str, msg: str) -> None:
        self.warnings.append(f"{where}: {msg}")

    def notice(self, msg: str) -> None:
        self.notices.append(msg)


def check_profile_chain(name, profiles, profile_extends, report, seen=None):
    """Return the field list for a profile, with inherited fields applied first."""
    seen = seen or []
    if name in seen:
        report.error("profiles", f"inheritance cycle: {' -> '.join(seen + [name])}")
        return []
    parents = profile_extends.get(name, [])
    if not isinstance(parents, list):
        report.error(f"profileExtends.{name}", "must be a list")
        parents = []
    fields = []
    for parent in parents:
        if parent not in profiles:
            report.error(f"profileExtends.{name}", f"extends unknown profile {parent!r}")
            continue
        fields.extend(check_profile_chain(parent, profiles, profile_extends, report, seen + [name]))
    fields.extend(profiles.get(name) or [])
    return fields


def resolve(template, profiles, profile_extends, report):
    """Resolved field map for a template: profile chain, then extends, then own fields."""
    resolved: dict[str, dict] = {}
    hidden = set(template.get("hideFields") or [])
    for profile_name in template.get("extends") or []:
        if profile_name not in profiles:
            report.error(template["key"], f"extends unknown profile {profile_name!r}")
            continue
        for field in check_profile_chain(profile_name, profiles, profile_extends, report):
            resolved[field["key"]] = field
    for key in hidden:
        if key not in resolved:
            report.warn(
                template["key"],
                f"hideFields names {key!r}, which no profile provides — probably a typo",
            )
    for key in hidden:
        resolved.pop(key, None)
    for field in template.get("fields") or []:
        resolved[field["key"]] = field
    return resolved


def check_field(where, field, report):
    key = field.get("key")
    if not isinstance(key, str) or not KEY_RE.match(key):
        report.error(where, f"field key {key!r} is not snake_case")
        return
    where = f"{where}.{key}"

    if not isinstance(field.get("label"), str) or not field["label"]:
        report.error(where, "missing label")
    ftype = field.get("type")
    if ftype not in FIELD_TYPES:
        report.error(where, f"unknown type {ftype!r}")
        return

    if not isinstance(field.get("order"), int):
        report.error(where, "missing integer order")

    prefill = field.get("prefill")
    if prefill is not None and prefill not in PREFILLS:
        report.error(where, f"prefill {prefill!r} not in {sorted(PREFILLS)}")

    if ftype == "choice":
        choices = field.get("choices")
        if not isinstance(choices, list) or not choices:
            report.error(where, "choice field needs a non-empty choices list")
        else:
            if len(choices) != len(set(choices)):
                report.error(where, "duplicate choice slugs")
            for choice in choices:
                if not isinstance(choice, str) or not CHOICE_RE.match(choice):
                    report.error(
                        where,
                        f"choice {choice!r} must be a lower-case slug "
                        "(letters, digits, underscore)",
                    )

    if ftype == "size" and field.get("unit") not in UNITS:
        report.error(where, f"size field needs a unit from {sorted(UNITS)}")
    if ftype == "decimal" and not isinstance(field.get("scale"), int):
        report.error(where, "decimal field needs an integer scale")
    if field.get("unit") is not None and field["unit"] not in UNITS:
        report.error(where, f"unknown unit {field['unit']!r}")

    if "default" in field and ftype == "choice":
        if field["default"] not in (field.get("choices") or []):
            report.error(where, f"default {field['default']!r} is not one of its choices")


def check_show_if(where, field, resolved, report):
    expr = field.get("showIf")
    if expr is None:
        return
    parts = expr.split()
    if len(parts) != 3 or parts[1] not in SHOWIF_OPS:
        report.error(
            where,
            f"showIf {expr!r} must read '<field> <op> <value>' with op in {sorted(SHOWIF_OPS)}",
        )
        return
    target, _, literal = parts
    other = resolved.get(target)
    if other is None:
        report.error(where, f"showIf points at unknown field {target!r}")
        return
    if other.get("type") == "choice" and literal not in (other.get("choices") or []):
        report.error(where, f"showIf compares {target!r} to {literal!r}, not one of its choices")


def check_synonym_collisions(templates, report):
    claims: dict[str, list[tuple[str, int]]] = {}
    for template in templates:
        priority = template.get("labelPriority", 0)
        for synonym in template.get("labelSynonyms") or []:
            claims.setdefault(synonym.strip().lower(), []).append((template["key"], priority))
    for synonym, owners in sorted(claims.items()):
        if len(owners) < 2:
            continue
        keys = sorted({key for key, _ in owners})
        if len(keys) < 2:
            continue
        priorities = {priority for _, priority in owners}
        if len(priorities) == 1:
            report.error(
                "labelSynonyms",
                f"{synonym!r} is claimed by {', '.join(keys)} at the same priority "
                f"({priorities.pop()}) — it can never resolve",
            )
        else:
            report.warn(
                "labelSynonyms",
                f"{synonym!r} claimed by {', '.join(keys)}; resolved by priority — confirm this is intended",
            )


def validate(data: dict, report: Report) -> None:
    for key in ENVELOPE_KEYS:
        if key not in data:
            report.error("envelope", f"missing required key {key!r}")
    if "templates" not in data:
        return

    for key in ("schemaVersion", "contentVersion"):
        value = data.get(key)
        if not isinstance(value, str) or not SEMVER_RE.match(value):
            report.error("envelope", f"{key} must be a semver string, got {value!r}")

    currency = data.get("currency")
    if not isinstance(currency, str) or not CURRENCY_RE.match(currency):
        report.error("envelope", f"currency must be a 3-letter code, got {currency!r}")

    source = data.get("valueBandSource")
    if not isinstance(source, str) or source.startswith("placeholder"):
        report.notice(
            "valueBandSource is "
            + (f"{source!r}" if source else "missing")
            + " — the value bands are placeholders, not sourced prices (Appendix B.6)"
        )

    profiles = data.get("profiles") or {}
    profile_extends = data.get("profileExtends") or {}
    if not isinstance(profiles, dict) or not profiles:
        report.error("envelope", "profiles must be a non-empty object")
        return

    for name, fields in profiles.items():
        if not isinstance(fields, list):
            report.error(f"profiles.{name}", "must be a list of fields")
            continue
        for field in fields:
            if not isinstance(field, dict) or "key" not in field:
                report.error(f"profiles.{name}", "every field needs a key")
                continue
            check_field(f"profiles.{name}", field, report)
    for name, parents in profile_extends.items():
        if name not in profiles:
            report.error("profileExtends", f"declares parents for unknown profile {name!r}")
        for parent in parents if isinstance(parents, list) else []:
            if parent not in profiles:
                report.error(f"profileExtends.{name}", f"unknown parent profile {parent!r}")

    condition_choices = {
        field["key"]: set(field.get("choices") or [])
        for field in profiles.get("base") or []
        if isinstance(field, dict) and field.get("type") == "choice"
    }
    factors = data.get("conditionFactors") or {}
    if not isinstance(factors, dict) or not factors:
        report.error("envelope", "conditionFactors must be a non-empty object")
    elif "condition" in condition_choices:
        missing = condition_choices["condition"] - set(factors)
        if missing:
            report.error("conditionFactors", f"missing factors for conditions {sorted(missing)}")

    templates = data.get("templates") or []
    keys = [template.get("key") for template in templates if isinstance(template, dict)]
    for key, count in {key: keys.count(key) for key in keys}.items():
        if count > 1:
            report.error("templates", f"duplicate template key {key!r}")

    for template in templates:
        if not isinstance(template, dict):
            report.error("templates", "every template must be an object")
            continue
        key = template.get("key")
        if not isinstance(key, str) or not KEY_RE.match(key):
            report.error("templates", f"template key {key!r} is not snake_case")
            continue

        if not isinstance(template.get("displayName"), str) or not template["displayName"]:
            report.error(key, "missing displayName")
        if template.get("group") not in GROUPS:
            report.error(key, f"group {template.get('group')!r} not in {sorted(GROUPS)}")
        priority = template.get("labelPriority")
        if not isinstance(priority, int) or not 0 <= priority <= 100:
            report.error(key, "labelPriority must be an integer 0-100")
        if not isinstance(template.get("asksForLabelPhoto"), bool):
            report.error(key, "asksForLabelPhoto must be true or false")
        if not isinstance(template.get("labelSynonyms"), list):
            report.error(key, "labelSynonyms must be a list")
        if not isinstance(template.get("extends"), list) or not template["extends"]:
            report.error(key, "extends must be a non-empty list of profiles")
        if "notes" in template and not isinstance(template["notes"], str):
            report.error(key, "notes must be a string")

        band = template.get("valueBand") or {}
        try:
            low, median, high = band["low"], band["median"], band["high"]
            if not all(isinstance(v, (int, float)) for v in (low, median, high)):
                raise TypeError
            if not low <= median <= high:
                report.error(key, "valueBand must satisfy low <= median <= high")
            elif low < 0:
                report.error(key, "valueBand cannot be negative")
        except (KeyError, TypeError):
            report.error(key, "valueBand needs numeric low, median and high")

        resolved = resolve(template, profiles, profile_extends, report)
        for required in REQUIRED_RESOLVED:
            if required not in resolved:
                report.error(key, f"resolves without {required!r} — totals and exports depend on it")

        asks = template.get("asksForLabelPhoto") is True
        prompt = template.get("labelPhotoPrompt")
        if asks and not (isinstance(prompt, str) and prompt.strip()):
            report.error(key, "asksForLabelPhoto is true but labelPhotoPrompt is missing")
        if asks and not any(field.get("prefill") == "ocr" for field in resolved.values()):
            report.warn(key, "asks for a label photo but nothing resolves with prefill 'ocr'")
        if not asks and prompt:
            report.warn(key, "has a labelPhotoPrompt but asksForLabelPhoto is false")

        for field in template.get("fields") or []:
            if not isinstance(field, dict) or "key" not in field:
                report.error(key, "every field needs a key")
                continue
            check_field(key, field, report)

        for where, field in (("profiles", f) for f in resolved.values()):
            check_show_if(f"{key}.{field['key']}", field, resolved, report)

        orders = [field["order"] for field in resolved.values() if isinstance(field.get("order"), int)]
        if len(orders) != len(set(orders)):
            report.warn(key, "duplicate order values in the resolved template")

    fallback = data.get("fallbackKey")
    if fallback not in keys:
        report.error("envelope", f"fallbackKey {fallback!r} does not exist in templates")
    else:
        entry = next(t for t in templates if t["key"] == fallback)
        if entry.get("labelSynonyms"):
            report.warn(fallback, "the fallback should not be matched by label")
        if entry.get("labelPriority") != 0:
            report.warn(fallback, "the fallback should have labelPriority 0")

    check_synonym_collisions([t for t in templates if isinstance(t, dict)], report)


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate a category-template catalogue.")
    parser.add_argument(
        "path",
        nargs="?",
        default="spec/category-templates.v1.json",
        type=Path,
        help="catalogue JSON to check (default: spec/category-templates.v1.json)",
    )
    parser.add_argument("--strict", action="store_true", help="treat warnings as errors")
    parser.add_argument("--quiet", action="store_true", help="only print the verdict")
    args = parser.parse_args()

    if not args.path.is_file():
        print(f"FAIL  {args.path} not found", file=sys.stderr)
        return 1

    try:
        data = json.loads(args.path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        print(f"FAIL  {args.path} is not valid JSON: {exc}", file=sys.stderr)
        return 1
    if not isinstance(data, dict):
        print(f"FAIL  {args.path} must contain a JSON object", file=sys.stderr)
        return 1

    report = Report()
    validate(data, report)

    templates = data.get("templates") or []
    if not args.quiet:
        groups: dict[str, int] = {}
        for template in templates:
            if isinstance(template, dict):
                groups[template.get("group", "?")] = groups.get(template.get("group", "?"), 0) + 1
        size_kb = args.path.stat().st_size / 1024
        print(
            f"{args.path}: schema {data.get('schemaVersion')} "
            f"content {data.get('contentVersion')} "
            f"({size_kb:.1f} KB, budget 60)"
        )
        print(f"templates: {len(templates)} | groups: {dict(sorted(groups.items()))}")
        print(
            "label-photo templates: "
            f"{sum(1 for t in templates if isinstance(t, dict) and t.get('asksForLabelPhoto'))}"
        )
        for notice in report.notices:
            print(f"NOTE  {notice}")
        for warning in report.warnings:
            print(f"WARN  {warning}")
        for error in report.errors:
            print(f"ERROR {error}")

    failed = bool(report.errors) or (args.strict and bool(report.warnings))
    if failed:
        print(
            f"FAIL  {len(report.errors)} error(s), {len(report.warnings)} warning(s)"
        )
        return 1
    print(f"PASS  {len(report.warnings)} warning(s)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
