"""Check reflective startup paths in the packaged release after R8 runs."""
import subprocess
import sys

required = {
    "androidx/startup/InitializationProvider": "()V",
    "lol/bestai/rjnish/RjnishApplication": "()V",
    "androidx/work/impl/WorkDatabase_Impl": "()V",
    "lol/bestai/rjnish/MainActivity": "()V",
    "lol/bestai/rjnish/ui/PhoneSaveWorker": "(Landroid/content/Context;Landroidx/work/WorkerParameters;)V",
}


def verify(dexdump, apk):
    missing = dict(required)
    cls = name = signature = None
    with subprocess.Popen([dexdump, apk], stdout=subprocess.PIPE, text=True,
                          errors="replace") as process:
        for line in process.stdout:
            if line.startswith("  Class descriptor"):
                cls = line.split("'")[1][1:-1]
                name = signature = None
            elif cls in missing:
                field, _, value = line.strip().partition(":")
                value = value.strip().strip("'")
                if field.strip() == "name":
                    name = value
                elif field.strip() == "type":
                    signature = value
                elif field.strip() == "access" and "PUBLIC" in value and name == "<init>" and signature == missing[cls]:
                    del missing[cls]
        if process.wait():
            raise SystemExit("Unable to inspect APK")
    if missing:
        raise SystemExit("Missing required public constructors in release APK: " + ", ".join(missing))
    print("Release startup constructors verified")


if __name__ == "__main__":
    verify(*sys.argv[1:])
