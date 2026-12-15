"""PC 파일과 APK 자산을 대조하고 Chromium에서 네이티브 호출 경계를 시험한다."""
from pathlib import Path
from zipfile import ZipFile
from urllib.parse import urlparse
import mimetypes
from io import BytesIO
from playwright.sync_api import sync_playwright

root=Path(__file__).resolve().parents[1]
apk=root/'glasses-android/app/build/outputs/apk/debug/app-debug.apk'
with ZipFile(apk) as archive:
    manifest=archive.read("assets/ko-files.properties").decode().splitlines()
    with ZipFile(BytesIO(archive.read("assets/vosk-model-small-ko-0.22.zip"))) as model:
        assert model.testzip() is None
        assert set(manifest)=={f"{i.filename.split('/',1)[1]}={i.file_size},{i.CRC}" for i in model.infolist()
                              if not i.is_dir() and not i.filename.endswith('README')}
    files={name[len("assets/web/"):]:archive.read(name) for name in archive.namelist() if name.startswith("assets/web/")}
assert files and all(body==(root/path).read_bytes() for path,body in files.items())
print(len(files),'shared files')
origin='https://appassets.androidplatform.net'
def route(req):
    name=urlparse(req.request.url).path.lstrip('/')
    if name in files:
        req.fulfill(body=files[name],content_type=mimetypes.guess_type(name)[0]+'; charset=utf-8')
    else:
        req.fulfill(status=404,body='missing')

with sync_playwright() as pw:
    browser=pw.chromium.launch(headless=True,args=['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream'])
    p=browser.new_page(viewport={'width':390,'height':844})
    p.route('**/*',route)
    errors=[]
    p.on('pageerror',lambda e:errors.append(str(e)))
    p.on('dialog',lambda d:d.accept())
    p.set_default_timeout(3500)
    p.add_init_script("""window.actions=[];window.entries=[];
    window.cfg={version:"0.9",buildTime:"1215-0009",provider:1,liveModel:'gemini-4-live',saved:{},live:false,configured:false,alias:'마마',device:5,backup:-1,devices:[{id:5,name:'이어폰',bluetooth:true,battery:0},{id:6,name:'안경',bluetooth:true},{id:7,name:'휴대폰 스피커'}],status:'대기',model:''};
    window.MyAI={
      snapshot:()=>JSON.stringify(cfg),
      post:raw=>{const o=JSON.parse(raw);actions.push(o);
       if(o.action==='test'){cfg.saved[o.provider]=true;cfg.configured=true;cfg.model=o.model;Phone.tested(o.ticket,true,'응답 확인 · 서울')}
       if(o.action==='live')cfg.live=o.on;
       if(o.action==='auto')Object.assign(cfg,{active:true,auto:true,status:'마마야 · 호출 대기'});
       if(o.action==='stop')Object.assign(cfg,{active:false,auto:false,streaming:false,status:'중지됨'});
       if(o.action==='route')Object.assign(cfg,o);
       if(o.action==='provider'){cfg.provider=o.provider;cfg.configured=!!cfg.saved[o.provider];Phone.changed()}
       if(o.action==='ask')Phone.answer('응답')},
      notes:()=>JSON.stringify(entries),
      memory:q=>{entries.push({text:q.slice(4),id:'1',date:Date.now()});return '이 휴대폰에 기억했어요.'},
      forget:()=>entries=[]
    }""")
    p.goto(origin+'/dashboard.html')
    assert not errors,errors
    assert p.inner_text('#app-version')=='V 0.9'
    assert p.inner_text('#home-batt')=='이어폰 · 0%\n안경 · 잔량 미확인'
    p.evaluate("cfg.devices[0].battery=83;Phone.changed()")
    assert '83%' in p.inner_text('#home-batt')
    p.screenshot(path=str(root/'dist/MaMa-AI-0.7-preview.png'))
    assert p.locator('.shelf button').count()==6
    p.click('[data-group="0"]');p.fill('#memo','주차 B12');p.click('#remember')
    assert 'B12' in p.inner_text('#entries')
    p.click('[data-delete]');p.click('#back')
    p.click('[data-group="1"]');p.locator('#tools button').nth(1).click()
    p.click('nav [data-page="1"]');p.click('[data-native="scan"]')
    p.evaluate("""cfg.connected=[...cfg.devices.filter(d=>d.bluetooth),{name:'음악 장치',role:'미디어'},{name:'센서',role:'BLE'}];Phone.changed()""")
    assert '음악 장치 · 미디어' in p.inner_text('#connected-batt')
    assert '센서 · BLE' in p.inner_text('#connected-batt')
    assert '음악 장치' not in p.inner_text('#role-mic')
    for role in ['mic','speaker','cam','cam2']:
        assert p.is_visible('#role-'+role)
    p.select_option('#role-mic','6')
    assert p.input_value('#role-speaker')=='6'
    p.evaluate("document.querySelector('main').scrollTop=0")
    p.screenshot(path=str(root/'dist/MaMa-AI-0.7-roles.png'))
    p.click('nav [data-page="4"]');assert '대기' in p.inner_text('#wake-log-body')
    p.click('#ai-badge');p.fill('#secret','mock-key')
    assert p.locator('#secret').get_attribute('type')=='password'
    p.click('#ai-connect')
    assert '서울' in p.inner_text('#test-result')
    assert 'mock-key' not in p.inner_text('body')
    assert p.input_value('#secret')==''
    assert p.locator('#ai-overview button').count()==3
    assert p.input_value('#wake-input')=='6'
    p.click('[data-native="update"]')
    p.click('[data-ai="2"]')
    assert '미연결' in p.inner_text('#ai-details')
    p.click('[data-ai="1"]')
    assert '키 저장됨' in p.inner_text('#ai-details')
    p.click('#live-row')
    assert p.is_checked('#live-talk')
    assert p.is_visible('#auto-row') and p.is_visible('#cam-row')
    p.click('#auto-row')
    p.wait_for_function("document.querySelector('#voice-once').disabled")
    assert p.is_checked('#auto-wake')
    p.click('#live-row')
    p.wait_for_timeout(500)
    assert not p.is_checked('#live-talk') and p.is_checked('#auto-wake')
    p.click('#live-row')
    p.click('nav [data-page="0"]')
    assert '호출 대기' in p.inner_text('#home-state')
    p.evaluate("Object.assign(cfg,{streaming:true,status:'대화 중 · 듣는 중'});cfg.devices[0].batteryInfo='Android 12:35'")
    p.wait_for_function("document.querySelector('#home-state').textContent.includes('Gemini Live · 대화 중')")
    assert 'Android 12:35' in p.inner_text('#home-batt')
    p.screenshot(path=str(root/'dist/MaMa-AI-0.7-live.png'))
    p.click('nav [data-page="3"]')
    assert p.is_checked('#live-talk') and p.is_checked('#auto-wake')
    p.click('#auto-row')
    p.wait_for_function("!document.querySelector('#voice-once').disabled")
    assert not p.is_checked('#auto-wake')
    p.click('#voice-once')
    p.evaluate("document.querySelector('main').scrollTop=0")
    p.screenshot(path=str(root/'dist/MaMa-AI-0.7-settings.png'))
    p.click('#cam-test')
    p.wait_for_selector('#cam-shot')
    p.evaluate("window.testJPEG=document.querySelector('#cam-shot').src.split(',')[1]")
    assert p.locator('#cam-shot').get_attribute('src').startswith('data:image/jpeg')
    p.locator('#ai-connect').scroll_into_view_if_needed()
    p.screenshot(path=str(root/'dist/MaMa-AI-0.7-key.png'))
    for h in (800,440):
        p.set_viewport_size({'width':360,'height':h})
        assert p.evaluate("document.querySelector('nav').getBoundingClientRect().bottom<=innerHeight+1")

    p.click('nav [data-page="0"]');p.click('[data-voice]')
    p.fill('#ask input','안녕하세요');p.press('#ask input','Enter')
    assert '응답' in p.inner_text('#answer')
    assert p.evaluate("actions.map(o=>o.action)")==['selectPhoto','scan','route','test','update','provider','provider','live','auto','live','live','stop','once','voice','ask']
    # Delay capture and verify the native bridge only receives the pictured turn.
    p.evaluate("""() => {
      Cam.enabled=()=>true;
      Cam.capture=()=>new Promise(done=>window.finishShot=done);
      LiveTalk.nativeTurn('42','이게 뭐야?','');
      window.pendingShot=Phone.photo('token','42');
    }""")
    assert not p.evaluate("actions.some(a=>a.action==='frame')")
    p.evaluate("""async () => {
      const data=window.testJPEG;
      finishShot({data});await pendingShot;
    }""")
    assert p.evaluate("""() => {
      const frame=actions.at(-1),image=document.querySelector('#talk-log img');
      return frame.action==='frame'&&frame.token==='token'&&frame.data&&image.src==='data:image/jpeg;base64,'+frame.data;
    }""")
    assert not errors,errors
    browser.close()
