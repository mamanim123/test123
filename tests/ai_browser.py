"""로컬 가상 제공사로 AI 선택과 호출 대기 시간 검증. 실제 키·마이크 사용 없음."""
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from threading import Thread
from playwright.sync_api import sync_playwright

server=ThreadingHTTPServer(('127.0.0.1',0),SimpleHTTPRequestHandler)
Thread(target=server.serve_forever,daemon=True).start()
with sync_playwright() as pw:
    browser=pw.chromium.launch(headless=True)
    p=browser.new_page(viewport={'width':390,'height':844})
    p.set_default_timeout(4000)
    errors=[]
    calls=[]
    p.on('pageerror',lambda e:errors.append(str(e)))
    def relay(route):
        h=route.request.headers
        name=h['x-provider']
        calls.append(name)
        assert h['x-api-key']=='test-'+name
        assert h['x-model']
        data={'gemini':{'candidates':[{'content':{'parts':[{'text':name}]}}]},
              'gpt':{'output':[{'content':[{'text':name}]}]},
              'muse':{'choices':[{'message':{'content':name}}]}}
        route.fulfill(json={'ok':True,'data':data[name]})
    p.route('**/ai',relay)
    p.route('**/ai/saved',lambda r:r.fulfill(json={'ok':True,'saved':{}}))
    p.route('**/ai/forget',lambda r:r.fulfill(json={'ok':True}))
    p.add_init_script("window.badges=[];\n    document.addEventListener('DOMContentLoaded',()=>{\n      const badge=document.querySelector('#ai-badge');\n      new MutationObserver(()=>badges.push(badge.textContent)).observe(badge,{childList:true});\n    });")
    p.goto('http://127.0.0.1:%s/dashboard.html'%server.server_port,wait_until='networkidle')
    def update(route):
        active=route.request.url.endswith('/start')
        route.fulfill(json={'ok':True,'active':active,'busy':False,'message':'대기 중' if active else '꺼짐'})
    p.route('**/phone/*',update)
    p.click('#ai-badge')
    p.click('#pc-update button')
    p.wait_for_function("document.querySelector('#pc-update p').textContent==='대기 중'")
    p.click('#pc-update button')
    p.wait_for_function("document.querySelector('#pc-update p').textContent==='꺼짐'")
    p.evaluate("window.now=100000;Date.now=()=>window.now")
    for i,name in enumerate(['gemini','gpt','muse']):
        p.click('nav [data-page="3"]')
        p.locator('#ai-overview button').nth(i).click()
        if name=='muse':
            for index,url in enumerate(['https://muse.ai/','https://dev.meta.ai/']):
                p.context.route(url,lambda route:route.fulfill(body='login'))
                with p.expect_popup() as popup:
                    p.locator('#muse-login a').nth(index).click()
                popup.value.wait_for_url(url)
                assert popup.value.evaluate('window.opener===null')
                popup.value.close()
            assert p.inner_text('#ai-badge')=='뮤즈 · 미연결'
            p.locator('#ai-overview button').nth(0).click()
            assert p.inner_text('#ai-badge')=='Gemini · 연결됨 · 사용 중'
            assert p.locator('#muse-login').count()==0
            p.locator('#ai-overview button').nth(2).click()
        p.fill('#auth input[type=password]','test-'+name)
        p.click('#ai-connect')
        p.wait_for_function("document.querySelector('#ai-badge').dataset.kind==='ready'")
        assert name in p.inner_text('#ai-proof')
        assert '사용 중' in p.inner_text('#ai-details')
        assert len(p.locator('#ai-overview [data-kind=ready]').all())==i+1
        assert p.input_value('#engine')==('gemini' if i==0 else 'browser')
        p.click('nav [data-page="2"]')
        def ask(q):
            p.fill('#ask input',q)
            p.locator('#ask input').press('Enter')
        ask('마마야 질문입니다')
        p.wait_for_function("n=>document.querySelector('#answer p').textContent===n",arg=name)
        p.evaluate("window.now+=11999")
        with p.expect_response('**/ai'):
            ask('추가 질문')
        p.evaluate("window.now+=12000")
        p.evaluate("document.querySelector('#msg').textContent=''")
        with p.expect_response('**/ai'):
            ask('다시 질문')
        assert '이름을 먼저' not in p.inner_text('#msg')
        assert calls[-4:]==[name]*4
        assert 'test-' not in p.evaluate("JSON.stringify(localStorage)")
    assert len(calls)==12 and not errors,(calls,errors)
    assert p.evaluate("badges.some(s=>s.includes('연결 확인 중'))")
    assert p.evaluate("badges.some(s=>s.includes('답변 생성 중'))")
    assert p.inner_text('#ai-badge')=='뮤즈 · 연결됨 · 사용 중'
    p.click('#ai-badge')
    p.locator('#ai-overview button').first.click()
    assert p.inner_text('#ai-badge')=='Gemini · 연결됨 · 사용 중'
    assert '사용 중' not in p.locator('#ai-overview button').last.inner_text()
    p.click('#ai-off')
    p.wait_for_function("document.querySelector('#ai-badge').dataset.kind==='off'")
    assert p.inner_text('#ai-badge')=='Gemini · 미연결'
    assert p.locator('#ai-proof').is_hidden()
    p.fill('#auth input[type=password]','test-gemini')
    p.click('#ai-connect')
    p.wait_for_function("document.querySelector('#ai-badge').dataset.kind==='ready'")
    p.route('**/ai',lambda route:route.fulfill(json={'ok':False,'status':401}))
    p.click('#ai-connect')
    p.wait_for_function("document.querySelector('#ai-badge').dataset.kind==='error'")
    assert p.locator('#ai-proof').is_hidden()
    assert '401' in p.inner_text('#auth [role=status]')
    p.reload(wait_until='networkidle')
    assert p.inner_text('#ai-badge')=='Gemini · 미연결'
    p.route('**/ai/saved',lambda r:r.fulfill(json={'ok':True,'saved':{'gemini':{'model':'test-model','checked':'today'}}}))
    p.reload(wait_until='networkidle')
    p.wait_for_function("document.querySelector('#ai-badge').dataset.kind==='saved'")
    assert '키 저장됨' in p.inner_text('#ai-badge')
    p.click('#ai-badge')
    assert p.input_value('#engine')=='gemini'
    assert not errors,errors
    browser.close()
