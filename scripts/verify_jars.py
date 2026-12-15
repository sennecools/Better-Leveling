#!/usr/bin/env python3
"""Check test results and packaged jars of all targets, or only those named as arguments (e.g. 1.21.1-neoforge)."""

import io
import json
import sys
import tomllib
import xml.etree.ElementTree as ElementTree
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MINECRAFT_VERSIONS = ["1.21"] + [f"1.21.{patch}" for patch in range(1, 12)]
TARGETS = [f"{mc}-{loader}" for mc in MINECRAFT_VERSIONS for loader in ("fabric", "neoforge")]
MINIMUM_TESTS = 267
OPTIONAL_MODS = ("simpleeconomy", "ftbquests", "ftbchunks", "ftbessentials", "cobblemon")
MIXIN_PACKAGE = "com.betterleveling.mixin.ftbessentials"
MIXIN_PLUGIN = "com.betterleveling.mixin.BetterLevelingMixinPlugin"
HOME_MIXIN = "HomeManagerMixin"
EMBEDDED_SQLITE = "META-INF/embedded/sqlite-jdbc.jar"


def read_properties(path):
    return read_properties_text(path.read_text(encoding="utf-8"))


def read_properties_text(text):
    properties = {}
    for line in text.splitlines():
        if line.strip() and not line.lstrip().startswith("#"):
            key, _, value = line.partition("=")
            properties[key.strip()] = value.strip()
    return properties


def require(errors, label, actual, expected):
    if actual != expected:
        errors.append(f"{label} is {actual!r}, expected {expected!r}")


def class_file(name):
    return name.replace(".", "/") + ".class"


def check_tests(errors, directory):
    totals = dict.fromkeys(("tests", "skipped", "failures", "errors"), 0)
    for report in directory.glob("*.xml"):
        suite = ElementTree.parse(report).getroot()
        for key in totals:
            totals[key] += int(suite.get(key, "0"))
    executed = totals["tests"] - totals["skipped"]
    if executed < MINIMUM_TESTS:
        errors.append(f"{executed} tests executed, expected at least {MINIMUM_TESTS}")
    if totals["failures"] or totals["errors"]:
        errors.append(f"{totals['failures']} test failures, {totals['errors']} test errors")


def check_contents(errors, jar):
    names = jar.namelist()
    if not any(name.startswith("com/betterleveling/") and name.endswith(".class") for name in names):
        errors.append("no com/betterleveling classes")
    for prefix, problem in (("com/simpleeconomy/", "bundles SimpleEconomy classes"),
                            ("org/slf4j/", "bundles slf4j classes"),
                            ("org/sqlite/", "exposes top-level org/sqlite classes instead of embedding the driver"),
                            ("org/spongepowered/", "bundles mixin classes")):
        if any(name.startswith(prefix) for name in names):
            errors.append(problem)
    for name in names:
        if not name.endswith(".jar"):
            continue
        for library in ("slf4j", "simpleeconomy"):
            if library in name.lower():
                errors.append(f"nests {library}: {name}")
        with zipfile.ZipFile(io.BytesIO(jar.read(name))) as nested:
            entries = nested.namelist()
        for prefix in ("org/slf4j/", "com/simpleeconomy/"):
            if any(entry.startswith(prefix) for entry in entries):
                errors.append(f"{name} contains {prefix} classes")


def check_mixins(errors, jar, mod):
    names = jar.namelist()
    config_name = f"{mod['mod_id']}.mixins.json"
    require(errors, "mixin configs",
            [name for name in names if name.endswith(".mixins.json")], [config_name])
    prefix = MIXIN_PACKAGE.replace(".", "/") + "/"
    require(errors, "mixin classes",
            [name for name in names if name.startswith(prefix) and name.endswith(".class")],
            [prefix + HOME_MIXIN + ".class"])
    if "META-INF/MANIFEST.MF" in names and b"MixinConfigs" in jar.read("META-INF/MANIFEST.MF"):
        errors.append("manifest declares MixinConfigs")
    if config_name not in names:
        return
    config = json.loads(jar.read(config_name))
    require(errors, "mixin config required", config.get("required"), False)
    require(errors, "mixin package", config.get("package"), MIXIN_PACKAGE)
    require(errors, "mixin plugin", config.get("plugin"), MIXIN_PLUGIN)
    require(errors, "mixins", [config.get(key, []) for key in ("mixins", "client", "server")],
            [[HOME_MIXIN], [], []])
    require(errors, "mixin defaultRequire", config.get("injectors", {}).get("defaultRequire"), 0)
    if class_file(MIXIN_PLUGIN) not in names:
        errors.append("mixin plugin class is missing")


def check_sqlite(errors, jar, directory, declared, sqlite_version):
    if any("sqlite" in entry for entry in declared):
        errors.append(f"declares nested sqlite jars: {declared}")
    names = jar.namelist()
    nested = [name for name in names if name.startswith(directory + "/") and "sqlite" in name]
    if nested:
        errors.append(f"nests sqlite as a loader-visible jar: {nested}")
    embedded = [name for name in names if name.endswith(".jar") and "sqlite" in name]
    require(errors, "embedded sqlite jars", embedded, [EMBEDDED_SQLITE])
    if EMBEDDED_SQLITE not in names:
        return
    with zipfile.ZipFile(io.BytesIO(jar.read(EMBEDDED_SQLITE))) as driver:
        entries = driver.namelist()
        if "org/sqlite/JDBC.class" not in entries:
            errors.append(f"{EMBEDDED_SQLITE} has no org/sqlite/JDBC.class")
        if "org/sqlite/core/NativeDB.class" not in entries:
            errors.append(f"{EMBEDDED_SQLITE} has no unrelocated org/sqlite/core/NativeDB.class")
        pom = "META-INF/maven/org.xerial/sqlite-jdbc/pom.properties"
        version = read_properties_text(driver.read(pom).decode("utf-8")).get("version") if pom in entries else None
        require(errors, "embedded sqlite-jdbc version", version, sqlite_version)


def check_neoforge(errors, jar, mod, target, sqlite_version):
    names = jar.namelist()
    if "fabric.mod.json" in names:
        errors.append("contains fabric.mod.json")
    if "META-INF/neoforge.mods.toml" not in names:
        errors.append("META-INF/neoforge.mods.toml is missing")
        return
    text = jar.read("META-INF/neoforge.mods.toml").decode("utf-8")
    if "${" in text:
        errors.append("neoforge.mods.toml has unexpanded placeholders")
    metadata = tomllib.loads(text)
    require(errors, "mixin declarations", [entry.get("config") for entry in metadata.get("mixins", [])],
            [f"{mod['mod_id']}.mixins.json"])
    require(errors, "modLoader", metadata.get("modLoader"), "javafml")
    require(errors, "loaderVersion", metadata.get("loaderVersion"), target["loader_version_range"])
    require(errors, "mods",
            [(entry.get("modId"), entry.get("version"), entry.get("displayTest"))
             for entry in metadata.get("mods", [])],
            [(mod["mod_id"], mod["mod_version"], "IGNORE_SERVER_VERSION")])
    dependencies = {entry.get("modId"): entry
                    for entry in metadata.get("dependencies", {}).get(mod["mod_id"], [])}
    for name, key in (("minecraft", "minecraft_version_range"), ("neoforge", "neo_version_range")):
        entry = dependencies.get(name, {})
        require(errors, f"{name} range", entry.get("versionRange"), target[key])
        require(errors, f"{name} dependency type", entry.get("type"), "required")
    for name, entry in dependencies.items():
        if name not in ("minecraft", "neoforge") and entry.get("type") != "optional":
            errors.append(f"{name} dependency is not optional")
    if "simpleeconomy" not in dependencies:
        errors.append("optional simpleeconomy dependency is missing")

    declared = []
    if "META-INF/jarjar/metadata.json" in names:
        declared = [entry["path"] for entry in json.loads(jar.read("META-INF/jarjar/metadata.json"))["jars"]]
    check_sqlite(errors, jar, "META-INF/jarjar", declared, sqlite_version)


def check_fabric(errors, jar, mod, target, sqlite_version):
    names = jar.namelist()
    if "META-INF/neoforge.mods.toml" in names:
        errors.append("contains META-INF/neoforge.mods.toml")
    if "fabric.mod.json" not in names:
        errors.append("fabric.mod.json is missing")
        return
    text = jar.read("fabric.mod.json").decode("utf-8")
    if "${" in text:
        errors.append("fabric.mod.json has unexpanded placeholders")
    metadata = json.loads(text)
    require(errors, "mixin declarations",
            [entry if isinstance(entry, str) else entry.get("config") for entry in metadata.get("mixins", [])],
            [f"{mod['mod_id']}.mixins.json"])
    require(errors, "id", metadata.get("id"), mod["mod_id"])
    require(errors, "version", metadata.get("version"), mod["mod_version"])
    depends = metadata.get("depends", {})
    require(errors, "minecraft range", depends.get("minecraft"), target["minecraft_version_range"])
    require(errors, "fabricloader range", depends.get("fabricloader"), f">={target['fabric_loader_version']}")
    if "fabric-api" not in depends:
        errors.append("fabric-api dependency is missing")
    for name in OPTIONAL_MODS:
        if name in depends:
            errors.append(f"{name} dependency is not optional")

    entrypoints = metadata.get("entrypoints", {})
    if not (entrypoints.get("main") or entrypoints.get("server")):
        errors.append("no main or server entrypoint")
    for entries in entrypoints.values():
        for entry in entries:
            value = entry if isinstance(entry, str) else entry["value"]
            entry_class = class_file(value.split("::")[0])
            if entry_class not in names:
                errors.append(f"entrypoint class {entry_class} is missing")

    declared = [entry["file"] for entry in metadata.get("jars", [])]
    check_sqlite(errors, jar, "META-INF/jars", declared, sqlite_version)


def check_target(name, mod):
    minecraft, loader = name.rsplit("-", 1)
    project = ROOT / "versions" / name
    errors = []
    check_tests(errors, project / "build" / "test-results" / "test")
    path = project / "build" / "libs" / f"{mod['mod_id']}-{loader}-{minecraft}-{mod['mod_version']}.jar"
    if not path.is_file():
        return errors + [f"missing jar {path.relative_to(ROOT)}"]
    target = read_properties(project / "gradle.properties")
    with zipfile.ZipFile(path) as jar:
        check_contents(errors, jar)
        check_mixins(errors, jar, mod)
        check = check_neoforge if loader == "neoforge" else check_fabric
        check(errors, jar, mod, target, mod["sqlite_jdbc_version"])
    return errors


def main(arguments):
    unknown = [name for name in arguments if name not in TARGETS]
    if unknown:
        print(f"unknown targets: {', '.join(unknown)}", file=sys.stderr)
        return 2
    mod = read_properties(ROOT / "gradle.properties")
    targets = arguments or TARGETS
    failed = 0
    for name in targets:
        errors = check_target(name, mod)
        if errors:
            failed += 1
            for error in errors:
                print(f"{name}: {error}")
    print(f"{len(targets) - failed}/{len(targets)} targets passed")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
