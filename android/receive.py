import http.server, threading, ssl, os, time, re, pathlib, json
from pathlib import Path
os.umask(0o077)
BASE=Path('/tmp/patang-live')
FILES=BASE/'frames'
FILES.mkdir(parents=True, exist_ok=True)
HOST=os.environ['PATANG_HOST']
PHONE=os.environ['PATANG_PHONE']
APK=Path(__file__).resolve().with_name('Patang-Live.apk')
class Server(http.server.ThreadingHTTPServer):
    def verify_request(self, request, addr):
        return addr[0] in (PHONE, HOST)
    def get_request(self):
        s,a=self.socket.accept()
        s.settimeout(8)
        if self.server_port==18765 and self.verify_request(s,a):
            s=ctx.wrap_socket(s,server_side=True,do_handshake_on_connect=False)
        return s,a
class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def reply(self,data,mime):
        self.send_response(200)
        self.send_header('Cache-Control','no-store')
        self.send_header('Content-Type',mime)
        self.send_header('Content-Length',str(len(data)))
        self.end_headers()
        self.wfile.write(data)
    def do_GET(self):
        if self.server.server_port!=18764 or self.path!='/Patang-Live.apk':
            return self.send_error(404)
        self.reply(APK.read_bytes(),'application/vnd.android.package-archive')
        print('APK downloaded',time.ctime(),flush=True)
    def do_POST(self):
        m=re.fullmatch('/([a-f0-9-]{36})/([0-9]{1,6})/([01])', self.path)
        if not m or self.server.server_port!=18765: return self.send_error(404)
        n=int(self.headers.get('Content-Length','-1'))
        if not 0<=n<=2000000 or self.headers.get('Content-Type')!='image/jpeg': return self.send_error(400)
        session,seq,overlay=m.groups()
        if n:
            data=self.rfile.read(n)
            if len(data)!=n or not data.startswith(b'\xff\xd8') or not data.endswith(b'\xff\xd9'):return self.send_error(400)
            p=FILES/f'{session}-{int(seq):06}.jpg'
            p.write_bytes(data)
            print('received',time.strftime('%T'),seq,n,'overlay',overlay,flush=True)
        (BASE/'status').write_text(json.dumps(dict(session=session,seq=seq,time=time.time(),overlay=overlay,size=n)))
        answer='hide'
        pointer=BASE/'pointer'
        if pointer.exists() and time.time()-pointer.stat().st_mtime<12:
            command=pointer.read_text().strip()
            if command.startswith(session+' '):answer=command[37:]
        self.reply((answer+'\n').encode(),'text/plain')
ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
ctx.load_cert_chain(BASE/'cert.pem',BASE/'key.pem')
servers=[Server((HOST,p),Handler) for p in (18764,18765)]
for s in servers:threading.Thread(target=s.serve_forever,daemon=True).start()
print('Ready',time.ctime(),flush=True)
end=time.monotonic()+7200
while time.monotonic()<end+1820:
    if servers and time.monotonic()>=end:
        for s in servers:s.shutdown();s.server_close()
        servers.clear()
    for p in FILES.glob('*.jpg'):
        if time.time()-p.stat().st_mtime>1800:p.unlink(missing_ok=True)
    time.sleep(5)
