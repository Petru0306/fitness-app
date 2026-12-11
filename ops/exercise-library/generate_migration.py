#!/usr/bin/env python3
"""Generates the Flyway migration that seeds the predefined exercise library from free-exercise-db.

free-exercise-db (https://github.com/yuhonas/free-exercise-db) is public domain (Unlicense): text
and photos can be used and redistributed freely, including in a published app. The dataset is
pinned to one commit and its exercises.json is checked against a known SHA-256, so the generated
SQL is reproducible byte for byte.

Usage (run once; the output is committed as a migration and never regenerated in place, because
applied migrations are never edited):

    python3 -I ops/exercise-library/generate_migration.py path/to/dist/exercises.json \
        > src/main/resources/db/migration/V19__seed_exercise_library.sql

The photos themselves are not in the database: ops/exercise-library/fetch-media.sh puts them in
EXERCISE_MEDIA_DIR, and the paths written here are relative to it.
"""
import hashlib
import json
import sys
import uuid

COMMIT = "1932bd844ae839ec2d9bcdc95be43f49636ee0d4"
EXERCISES_JSON_SHA256 = "213242e1b38e1f4519e1b65824c8af1a188e19693477fdfced65e063c4fb1069"
SOURCE = "free-exercise-db"
# Deterministic ids: regenerating gives the same UUIDs (uuid5 of source + dataset id).
NAMESPACE = uuid.UUID("6f1c3c9e-6b0e-4f5e-9a59-7d0c2a1f4e21")

# The dataset's muscles (17) onto the app's muscle groups. The fine-grained muscles are kept too
# (primary_muscles / secondary_muscles) and shown on the exercise's page.
MUSCLE_GROUP = {
    "abdominals": "core",
    "abductors": "glutes",
    "adductors": "legs",
    "biceps": "biceps",
    "calves": "calves",
    "chest": "chest",
    "forearms": "forearms",
    "glutes": "glutes",
    "hamstrings": "legs",
    "lats": "back",
    "lower back": "back",
    "middle back": "back",
    "neck": "neck",
    "quadriceps": "legs",
    "shoulders": "shoulders",
    "traps": "shoulders",
    "triceps": "triceps",
}

# The ten exercises seeded in V3 keep their ids and names (routines and history point at them);
# they get the content of their counterpart in the dataset, which is then not added a second time.
EXISTING = {
    "Bench Press": "Barbell_Bench_Press_-_Medium_Grip",
    "Incline Dumbbell Press": "Incline_Dumbbell_Press",
    "Deadlift": "Barbell_Deadlift",
    "Pull-Up": "Pullups",
    "Squat": "Barbell_Squat",
    "Leg Press": "Leg_Press",
    "Overhead Press": "Standing_Military_Press",
    "Barbell Curl": "Barbell_Curl",
    "Tricep Pushdown": "Triceps_Pushdown",
    "Plank": "Plank",
}

# Keys stored as-is and translated on the phone; spaces become underscores.
EQUIPMENT = {"barbell", "dumbbell", "other", "body only", "cable", "machine", "kettlebells", "bands",
             "medicine ball", "exercise ball", "foam roll", "e-z curl bar"}
CATEGORY = {"strength", "stretching", "plyometrics", "powerlifting", "olympic weightlifting", "strongman", "cardio"}
LEVEL = {"beginner", "intermediate", "expert"}
MECHANIC = {"compound", "isolation"}
FORCE = {"push", "pull", "static"}


def key(value, allowed, field, exercise_id):
    if value is None:
        return None
    if value not in allowed:
        sys.exit(f"{exercise_id}: unknown {field} {value!r}")
    return value.replace(" ", "_").replace("-", "")


def sql_text(value):
    if value is None:
        return "NULL"
    return "'" + value.replace("'", "''") + "'"


def sql_array(values):
    if not values:
        return "'{}'"
    return "ARRAY[" + ", ".join(sql_text(v) for v in values) + "]::text[]"


def clean(text):
    # Steps are shown as a numbered list; inner line breaks and doubled spaces are dataset noise.
    return " ".join(text.split())


def content_columns(e):
    eid = e["id"]
    for m in e["primaryMuscles"] + e["secondaryMuscles"]:
        if m not in MUSCLE_GROUP:
            sys.exit(f"{eid}: unknown muscle {m!r}")
    for image in e["images"]:
        if not image.startswith(eid + "/") or not image.endswith(".jpg"):
            sys.exit(f"{eid}: unexpected image path {image!r}")
    frames = [f"{SOURCE}/{image}" for image in e["images"]]
    return {
        "source": sql_text(SOURCE),
        "external_id": sql_text(eid),
        "equipment": sql_text(key(e.get("equipment"), EQUIPMENT, "equipment", eid)),
        "level": sql_text(key(e.get("level"), LEVEL, "level", eid)),
        "category": sql_text(key(e.get("category"), CATEGORY, "category", eid)),
        "mechanic": sql_text(key(e.get("mechanic"), MECHANIC, "mechanic", eid)),
        "force_type": sql_text(key(e.get("force"), FORCE, "force", eid)),
        "primary_muscles": sql_array([m.replace(" ", "_") for m in e["primaryMuscles"]]),
        "secondary_muscles": sql_array([m.replace(" ", "_") for m in e["secondaryMuscles"]]),
        "instructions": sql_array([clean(s) for s in e["instructions"] if clean(s)]),
        "media_frames": sql_array(frames),
        # Small preview for lists, made from the first frame by fetch-media.sh.
        "media_thumbnail": sql_text(f"{SOURCE}/{eid}/thumb.jpg" if frames else None),
    }


def main():
    raw = open(sys.argv[1], "rb").read()
    digest = hashlib.sha256(raw).hexdigest()
    if digest != EXERCISES_JSON_SHA256:
        sys.exit(f"exercises.json has SHA-256 {digest}, expected {EXERCISES_JSON_SHA256} (commit {COMMIT})")
    exercises = sorted(json.loads(raw), key=lambda e: e["id"])
    by_id = {e["id"]: e for e in exercises}
    missing = set(EXISTING.values()) - by_id.keys()
    if missing:
        sys.exit(f"mapped exercises not in the dataset: {missing}")

    out = [
        f"-- GENERATED by ops/exercise-library/generate_migration.py from free-exercise-db@{COMMIT}",
        "-- (public domain). Do not edit: applied migrations never change; changes go in a new migration.",
        "--",
        "-- The predefined exercise library: the ten exercises from V3 get their content, the rest of the",
        "-- dataset is added with deterministic ids. updated_at = now() on every row so that phones receive",
        "-- the library (and the content of exercises they already have) on their next pull.",
        "",
    ]
    for name, eid in EXISTING.items():
        cols = content_columns(by_id[eid])
        assignments = ",\n    ".join(f"{c} = {v}" for c, v in cols.items())
        out.append(f"UPDATE exercises SET\n    {assignments},\n    updated_at = now()\n"
                   f"WHERE created_by_user_id IS NULL AND name = {sql_text(name)};")
        out.append("")

    names = {n.lower() for n in EXISTING}
    reused = set(EXISTING.values())
    count = 0
    for e in exercises:
        if e["id"] in reused:
            continue
        if e["name"].lower() in names:
            sys.exit(f"duplicate exercise name {e['name']!r}")
        names.add(e["name"].lower())
        cols = content_columns(e)
        group = MUSCLE_GROUP[e["primaryMuscles"][0]]
        ex_id = uuid.uuid5(NAMESPACE, f"{SOURCE}:{e['id']}")
        columns = ["id", "muscle_group_id", "name", "is_custom", *cols.keys()]
        values = [f"'{ex_id}'", f"(SELECT id FROM muscle_groups WHERE name = '{group}')",
                  sql_text(clean(e["name"])), "FALSE", *cols.values()]
        out.append(f"INSERT INTO exercises ({', '.join(columns)})\nVALUES ({', '.join(values)});")
        count += 1

    out.append("")
    out.append(f"-- {len(EXISTING)} updated, {count} added.")
    sys.stdout.write("\n".join(out) + "\n")


if __name__ == "__main__":
    main()
