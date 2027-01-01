"""Read CPU ticks and Binder counters on a rooted Quest. No device writes."""
import argparse
import json
import shlex
import subprocess
import time

SAMPLE = """
set -e
lib=$(pidof com.oculus.panelapp.library)
server=$(pidof system_server)
cat /proc/uptime
head -1 /proc/stat
getconf CLK_TCK
for p in "$lib" "$server"; do
  awk '{print $1,$14+$15}' /proc/$p/stat
done
awk -v target="$lib" '/^proc /{p=$2} /^context /{ctx=$2} /^  BC_TRANSACTION:/ && p==target && ctx=="binder"{print $2}' /dev/binderfs/binder_logs/stats
"""


def sample(serial):
    output = subprocess.check_output(
        ["adb", "-s", serial, "shell", "su -c " + shlex.quote(SAMPLE)], text=True
    )
    uptime, cpu, hz, library, server, tx = output.strip().splitlines()
    ticks = [int(x) for x in cpu.split()[1:9]]
    return dict(seconds=float(uptime.split()[0]), hz=int(hz), total=sum(ticks),
                idle=ticks[3] + ticks[4], binder=int(tx),
                library_pid=int(library.split()[0]), library=int(library.split()[1]),
                server_pid=int(server.split()[0]), server=int(server.split()[1]))


def compare(a, b):
    def delta(key):
        return b[key] - a[key]
    if any(delta(k) for k in ("library_pid", "server_pid", "hz")) or delta("binder") < 0:
        raise RuntimeError("Process or counter changed, discard this sample")
    duration = delta("seconds")
    return dict(seconds=round(duration, 2), binder_per_sec=round(delta("binder") / duration, 2),
                device_cpu_pct=round(100 * (1 - delta("idle") / delta("total")), 2),
                **{k + "_core_pct": round(100 * delta(k) / duration / a["hz"], 2)
                   for k in ("library", "server")})


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("serial")
    parser.add_argument("--seconds", type=int, default=30)
    args = parser.parse_args()
    start = sample(args.serial)
    time.sleep(args.seconds)
    end = sample(args.serial)
    print(json.dumps(dict(start=start, end=end, result=compare(start, end)), indent=2))
