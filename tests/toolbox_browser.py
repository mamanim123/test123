"""가상 장치에서 카테고리와 장기기억 저장 및 삭제, 실시간 음성 연결 확인."""
from playwright.sync_api import sync_playwright
import threading
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler

server=ThreadingHTTPServer(('127.0.0.1',0),SimpleHTTPRequestHandler)
threading.Thread(target=server.serve_forever,daemon=True).start()
with sync_playwright() as pw:
    b=pw.chromium.launch(headless=True,args=['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream'])
    p=b.new_page(viewport={'width':390,'height':844})
    p.set_default_timeout(5000)
    errors=[]
    p.on('pageerror',lambda e:errors.append(str(e)))
    p.on('dialog',lambda d:d.accept())
    p.route('**/ai/saved',lambda r:r.fulfill(json={'ok':True,'saved':{'gpt':{'model':'test','checked':'today'}}}))
    p.add_init_script("""window.WebSocket=class {
     constructor(url){window.socketURL=url;setTimeout(()=>this.onopen(),10)}
     send(s){const m=JSON.parse(s);if(m.type==='session.update')this.onmessage({data:'{"type":"session.updated"}'});
       if(m.type==='input_audio_buffer.append')window.sent=m.audio}
     close(){window.closedSocket=true}
    }""")
    p.goto('http://127.0.0.1:%s/dashboard.html'%server.server_port,wait_until='networkidle')
    p.screenshot(path='/tmp/myai-home.png')
    p.click('nav [data-page="1"]')
    for role in ['mic','speaker','cam','cam2']:
        assert p.is_visible('#role-'+role)
    p.click('nav [data-page="0"]')
    p.click('[data-group="0"]')
    p.fill('#memo','주차 B12')
    p.click('#remember')
    p.reload(wait_until='networkidle')
    p.click('[data-group="0"]')
    p.fill('#lookup','B12')
    assert '주차' in p.inner_text('#entries')
    p.click('[data-delete]')
    assert '주차' not in p.inner_text('#entries')
    p.click('#back')
    p.click('[data-group="3"]')
    p.get_by_text('회의록 정리',exact=False).click()
    assert '회의 메모' in p.input_value('#ask input')
    p.click('#ai-badge')
    p.locator('#ai-overview button').nth(1).click()
    p.select_option('#engine','gpt')
    p.click('nav [data-page="2"]')
    p.click('#listen')
    p.wait_for_function('!!window.sent')
    assert p.evaluate("socketURL.endsWith('/realtime')")
    p.click('#listen')
    assert p.evaluate("closedSocket")
    p.click('#ai-badge')
    p.check('#cam-on')
    p.click('nav [data-page="0"]')
    p.click('[data-group="1"]')
    sent=[]
    def analyze(route):
        sent.append(route.request.post_data_json['input'][0]['content'][1]['image_url'])
        route.fulfill(json={'ok':True,'data':{'output':[{'content':[{'text':'사진 확인'}]}]}})
    p.route('**/ai',analyze)
    p.get_by_text('사물 설명',exact=False).first.click()
    p.wait_for_function("document.querySelector('#answer p').textContent==='사진 확인'")
    assert sent[0].startswith('data:image/jpeg;base64,')
    assert not errors,errors
    b.close()
