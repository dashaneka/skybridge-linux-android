"""Linux entry point. Only bind a single private address. No account imports."""
import argparse
import fcntl
import hashlib
import ipaddress
import os
from pathlib import Path
import shutil
import socket
import ssl
import subprocess
import sys
import tempfile


def discover():
    home = Path.home()
    extra = [home / b for b in (".local/bin", ".npm-global/bin", ".bun/bin", ".cargo/bin",
                                 ".opencode/bin", "bin", ".volta/bin", ".local/share/pnpm")]
    extra.extend(sorted((home / ".nvm/versions/node").glob("*/bin"),reverse=True))
    os.environ["PATH"] = os.pathsep.join(dict.fromkeys([d for d in os.get_exec_path() if os.path.isabs(d)] +
                                                       [str(p) for p in extra if p.is_dir()]))
    return {label: next((name for name in names if shutil.which(name)), None)
            for label,names in {"Antigravity":("agy","antigravity-cli"),"Codex":("codex",),
                                "Cursor":("cursor-agent",),"OpenCode":("opencode",)}.items()}


def address(value):
    if not value:
        with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as sock:
            try:
                sock.connect(("192.0.2.1",80))
                value=sock.getsockname()[0]
            except OSError:
                raise SystemExit("No route. Use ./setup.sh --host YOUR_WIFI_IP")
    ip=ipaddress.IPv4Address(value)
    if not any(ip in ipaddress.ip_network(n) for n in ("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16","100.64.0.0/10","127.0.0.0/8")):
        raise SystemExit("Use ./setup.sh --host with your private Wi-Fi or Tailscale IPv4 address.")
    return str(ip)


def certificate(folder,host):
    cert,key=folder/"bridge.crt",folder/"bridge.key"
    if (cert.is_file() and key.is_file() and
        subprocess.run(["openssl","x509","-in",cert,"-noout","-checkend","86400"],
                       capture_output=True).returncode==0 and
        ("IP Address:"+host) in subprocess.check_output(["openssl","x509","-in",cert,"-noout","-ext","subjectAltName"],text=True).strip().splitlines()[-1].strip().split(", ")):
        return cert,key
    with tempfile.TemporaryDirectory(dir=folder) as td:
        tmp=Path(td)
        subprocess.run(["openssl","req","-new","-x509","-nodes","-newkey","rsa:3072","-sha256",
                        "-days","365","-subj","/CN=SkyBridge","-addext","subjectAltName=IP:"+host,
                        "-keyout",tmp/"key","-out",tmp/"crt"],check=True,stderr=subprocess.DEVNULL)
        (tmp/"key").replace(key)
        (tmp/"crt").replace(cert)
    return cert,key


def main():
    os.umask(0o077)
    parser=argparse.ArgumentParser()
    parser.add_argument("--host")
    parser.add_argument("--pair",action="store_true")
    parser.add_argument("--forget",action="store_true")
    parser.add_argument("--check",action="store_true")
    args=parser.parse_args()
    found=discover()
    for name,cli in found.items():
        print(f"{name:15} {cli or 'not found'}")
    if args.check:
        return
    if os.geteuid()==0:
        raise SystemExit("Run as your own account, without sudo.")
    from config import ensure_data_dir, DATA_DIR
    import pairing
    ensure_data_dir()
    lock=(DATA_DIR/"running.lock").open("a")
    try:
        fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
    except BlockingIOError:
        raise SystemExit("A bridge is already running. Stop it with Ctrl+C first.")
    if args.forget:
        pairing.verifier.unlink(missing_ok=True)
        print("Phone revoked.")
        return
    if not any(found.values()) and not os.getenv("SKY_GGUF"):
        raise SystemExit("Install and sign in to Codex (codex) or Antigravity CLI (agy), then run ./setup.sh again.")
    host=address(args.host)
    cert,key=certificate(DATA_DIR,host)
    fingerprint=hashlib.sha256(ssl.PEM_cert_to_DER_cert(cert.read_text())).hexdigest()[:20].upper()
    import uvicorn
    from main import app
    print("\nSkyBridge · open the Android app on the same network")
    print("Computer address:",host)
    if args.pair or not pairing.verifier.exists():
        if not sys.stdout.isatty():
            raise SystemExit("Pair from an interactive terminal only.")
        print("Compare on both screens:", " ".join(fingerprint[i:i+4] for i in range(0,20,4)))
        print("Enter on your own phone only:",pairing.begin(),"(5 minutes)")
    else:
        print("Paired phone remembered. Use --pair to replace it.")
    print("Leave this window open. Ctrl+C stops sharing.\n",flush=True)
    uvicorn.run(app,host=host,port=18787,ssl_certfile=str(cert),ssl_keyfile=str(key),
                proxy_headers=False,access_log=False,log_level="warning")


if __name__=="__main__":
    main()
