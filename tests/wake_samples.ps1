# 프로젝트 루트에서 실행. Windows 한국어 Heami 음성으로 18문장 × 네 속도 생성
$ErrorActionPreference='Stop'
New-Item -ItemType Directory -Force -Path build/wake-samples | Out-Null
Add-Type -AssemblyName System.Speech
$s=New-Object System.Speech.Synthesis.SpeechSynthesizer
$s.SelectVoice('Microsoft Heami Desktop')
$f=New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000,[System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen,[System.Speech.AudioFormat.AudioChannel]::Mono)
foreach($rate in @(-2,0,2,4)){
$s.Rate=$rate
$i=0
foreach($q in @('마마야','마마 아','마마야 이게 뭐야','마마야 음악 틀어 줘','마마야 마마야','비서야','비서야 몇 시야','마마','오늘 날씨','엄마야','아마 내일','유튜브 열어','음악 틀어 줘','마음이 아파','지금 어디야','잠깐만','아니 마마야','마마야 어디 있는지 확인해 줘')){
$s.SetOutputToWaveFile((Join-Path $PWD "build/wake-samples/$rate.$i.wav"),$f)
$s.Speak($q)
$s.SetOutputToNull()
$i++
}}
$s.Dispose()
