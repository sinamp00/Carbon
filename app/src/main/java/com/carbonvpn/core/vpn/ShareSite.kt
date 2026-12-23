package com.carbonvpn.core.vpn

/**
 * The small website the shared port also serves: setup steps for the device that opens it, the
 * automatic proxy file and the Windows switch. Its "connected" light asks [CHECK_HOST], a name that
 * exists only through the proxy, so it is lit exactly when this device really uses the VPN.
 */
object ShareSite {
    const val CHECK_HOST = "carbon.share"
    const val LOCAL_NAME = "carbon.local"

    fun answer(target: String, address: String, port: Int, viaProxy: Boolean, vpnOn: Boolean): ByteArray =
        when (target.substringBefore('?').lowercase()) {
            "/ok" -> reply("application/json", """{"proxy":$viaProxy,"vpn":$vpnOn}""")
            "/proxy.pac", "/wpad.dat" -> reply("application/x-ns-proxy-autoconfig", pac(address, port))
            "/carbon-on.cmd" -> reply("application/octet-stream", switchOn(address, port), file = "Carbon-On.cmd")
            "/carbon-off.cmd" -> reply("application/octet-stream", switchOff(), file = "Carbon-Off.cmd")
            "/favicon.ico" -> reply("text/plain", "", status = "404 Not Found")
            else -> reply("text/html; charset=utf-8", PAGE.replace("{{ip}}", address).replace("{{port}}", port.toString()))
        }

    private fun reply(type: String, body: String, status: String = "200 OK", file: String? = null): ByteArray {
        val bytes = body.toByteArray()
        return ("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\n" +
            (file?.let { "Content-Disposition: attachment; filename=\"$it\"\r\n" } ?: "") +
            "Cache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n").toByteArray() + bytes
    }

    /** No "DIRECT" for websites: with the VPN off they stop, rather than quietly going around it. */
    private fun pac(address: String, port: Int) = """
        function FindProxyForURL(url, host) {
          if (host != "$CHECK_HOST" && (isPlainHostName(host) || /\.local$/i.test(host) ||
              /^(10|127|192\.168|169\.254|172\.(1[6-9]|2\d|3[01]))\.[\d.]+$/.test(host) || host == "::1")) return "DIRECT";
          return "PROXY $address:$port; SOCKS5 $address:$port";
        }
    """.trimIndent() + "\n"

    private const val KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings"
    /** Tells open programs that the proxy setting changed. */
    private const val REFRESH = "powershell -NoProfile -ExecutionPolicy Bypass -Command \"\$t=Add-Type -PassThru -Namespace C -Name W " +
        "-MemberDefinition '[DllImport(\\\"wininet.dll\\\")] public static extern bool InternetSetOption(IntPtr h,int o,IntPtr b,int l);';" +
        "[void]\$t::InternetSetOption([IntPtr]::Zero,39,[IntPtr]::Zero,0);[void]\$t::InternetSetOption([IntPtr]::Zero,37,[IntPtr]::Zero,0)\""

    private fun switchOn(address: String, port: Int) = listOf(
        "@echo off", "title Carbon",
        "set \"U=http://$address:$port/proxy.pac\"",
        "ping -n 1 -w 1500 $LOCAL_NAME >nul 2>&1 && set \"U=http://$LOCAL_NAME:$port/proxy.pac\"",
        "reg add \"$KEY\" /v AutoConfigURL /t REG_SZ /d \"%U%\" /f >nul || goto bad",
        REFRESH,
        "echo.", "echo   Carbon is ON for this PC.", "echo   Run Carbon-Off when you leave this hotspot.", "echo.",
        "timeout /t 5 >nul", "exit /b 0",
        ":bad", "echo   Windows did not accept the setting.", "pause", "",
    ).joinToString("\r\n")

    private fun switchOff() = listOf(
        "@echo off", "title Carbon",
        "reg delete \"$KEY\" /v AutoConfigURL /f >nul 2>&1",
        REFRESH,
        "echo.", "echo   Carbon is OFF for this PC.", "echo.", "timeout /t 4 >nul", "",
    ).joinToString("\r\n")

    private val PAGE = """<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Carbon</title><style>
:root{color-scheme:dark}*{box-sizing:border-box;margin:0}body{background:#000;color:#f3f3ee;font:16px/1.65 system-ui,"Segoe UI",Tahoma,sans-serif;padding:28px 18px 60px}
main{max-width:560px;margin:auto}h1{font-size:34px;line-height:1.2;font-weight:800;margin-bottom:18px}
.card{background:#0d0d0d;border:1px solid #1f1f1f;border-radius:24px;padding:18px 20px;margin-bottom:14px}
#light{display:flex;gap:14px;align-items:center}#light i{flex:none;width:12px;height:12px;border-radius:50%;background:#6b6b66}#light.on i{background:#8fe388}#light.warn i{background:#f5d25c}
#light b{display:block}small,.dim{color:#a2a29c;font-size:14px}
.tabs{display:flex;gap:6px;margin:22px 0 14px;overflow-x:auto}.tabs button{flex:1;background:#161616;color:#a2a29c;border:0;border-radius:99px;padding:12px 14px;font:600 14px inherit;font-family:inherit;white-space:nowrap}
.tabs button.on{background:#f3f3ee;color:#000}button,a.btn{cursor:pointer}button:focus-visible,a:focus-visible{outline:3px solid #7aa7ff;outline-offset:2px}
ol{padding-inline-start:22px}li{margin:8px 0}h2{font-size:17px;margin-bottom:6px}
.copy{display:flex;align-items:center;gap:10px;background:#161616;border-radius:16px;padding:10px 14px;margin:10px 0;direction:ltr}.copy code{flex:1;font:15px ui-monospace,Consolas,monospace;overflow-wrap:anywhere}
.copy button{background:#2a2a2a;color:#f3f3ee;border:0;border-radius:99px;padding:9px 15px;font:600 13px inherit;font-family:inherit}
a.btn{display:block;text-align:center;text-decoration:none;background:#f3f3ee;color:#000;font-weight:700;border-radius:99px;padding:14px;margin:10px 0}a.btn.two{background:#1c1c1c;color:#f3f3ee}
section{display:none}section.on{display:block}</style></head><body><main><h1>Carbon</h1>
<div class="card" id="light" role="status"><i></i><div><b></b><small></small></div></div>
<div class="tabs" id="tabs"></div><div id="steps"></div></main><script>
var fa=/^fa/i.test(navigator.language||''),ip='{{ip}}',port='{{port}}',pac='http://carbon.local:'+port+'/proxy.pac',pac2='http://'+ip+':'+port+'/proxy.pac',ua=navigator.userAgent;
if(fa){document.documentElement.lang='fa';document.documentElement.dir='rtl'}
function t(e,f){return fa?f:e}function c(v){return '<div class="copy"><code>'+v+'</code><button data-v="'+v+'">'+t('Copy','کپی')+'</button></div>'}
function ol(a){return '<ol>'+a.map(function(x){return '<li>'+x+'</li>'}).join('')+'</ol>'}
function card(h,b){return '<div class="card">'+(h?'<h2>'+h+'</h2>':'')+b+'</div>'}
var undo=card(t('When you leave','وقتی کارتان تمام شد'),'<span class="dim">'+t('Set the proxy back to Off, or this device has no internet on this Wi‑Fi while Carbon is off.','پراکسی را دوباره خاموش کنید؛ وگرنه تا کربن خاموش است این دستگاه روی همین وای‌فای اینترنت ندارد.')+'</span>');
var all=card(t('Every app, not only the browser','همهٔ برنامه‌ها، نه فقط مرورگر'),'<span class="dim">'+t('Install Carbon or v2rayNG on this phone and add this link. Calls and games work too.','کربن یا v2rayNG را روی این گوشی نصب و این لینک را اضافه کنید. تماس و بازی هم کار می‌کند.')+'</span>'+c('socks://'+ip+':'+port+'#Carbon'));
var os={
ios:['iPhone',card('',ol([t('Settings › Wi‑Fi, tap ⓘ next to this network.','تنظیمات › وای‌فای، کنار همین شبکه ⓘ را بزنید.'),t('Configure Proxy › Automatic.','پایین صفحه: Configure Proxy › Automatic.'),t('Paste this in URL, then Save:','این را در URL بگذارید و Save را بزنید:')])+c(pac))+undo],
android:['Android',all+card(t('Browser and most apps','مرورگر و بیشتر برنامه‌ها'),ol([t('Settings › Wi‑Fi, open this network and edit it.','تنظیمات › وای‌فای، همین شبکه را باز و ویرایش کنید.'),t('Advanced › Proxy › Manual.','گزینه‌های پیشرفته › پراکسی › دستی.'),t('Host name:','نام میزبان:')+c(ip),t('Port:','درگاه:')+c(port)]))+undo],
win:['Windows',card('','<a class="btn" href="/Carbon-On.cmd">'+t('Download the On switch','دانلود کلید روشن')+'</a><a class="btn two" href="/Carbon-Off.cmd">'+t('Download the Off switch','دانلود کلید خاموش')+'</a><span class="dim">'+t('Open the file. If Windows asks, choose More info › Run anyway.','فایل را باز کنید. اگر ویندوز پرسید: More info › Run anyway.')+'</span>')+card(t('Or by hand','یا دستی'),ol([t('Settings › Network & internet › Proxy.','Settings › Network & internet › Proxy'),t('Use setup script › Set up, turn it on and paste:','روبه‌روی Use setup script دکمهٔ Set up را بزنید، روشن کنید و این را بگذارید:')])+c(pac))],
mac:['Mac',card('',ol([t('System Settings › Wi‑Fi › Details, next to this network.','System Settings › Wi‑Fi، کنار همین شبکه Details'),t('Proxies › Automatic proxy configuration.','Proxies › Automatic proxy configuration'),t('Paste this in URL, then OK:','این را در URL بگذارید و OK را بزنید:')])+c(pac))+undo]};
var me=/iPhone|iPad/.test(ua)?'ios':/Android/.test(ua)?'android':/Mac/.test(ua)?(navigator.maxTouchPoints>1?'ios':'mac'):'win';
var tabs=document.getElementById('tabs'),steps=document.getElementById('steps');
Object.keys(os).forEach(function(k){var b=document.createElement('button');b.textContent=os[k][0];b.onclick=function(){show(k)};b.id='t-'+k;tabs.appendChild(b);var s=document.createElement('section');s.id='s-'+k;s.innerHTML=os[k][1]+'<p class="dim">'+t('If the address does not work, use ','اگر نشانی کار نکرد، این را بگذارید: ')+'<bdi>'+pac2+'</bdi></p>';steps.appendChild(s)});
function show(k){Object.keys(os).forEach(function(x){document.getElementById('t-'+x).className=x==k?'on':'';document.getElementById('s-'+x).className=x==k?'on':''})}show(me);
document.addEventListener('click',function(e){var v=e.target.getAttribute&&e.target.getAttribute('data-v');if(!v)return;var a=document.createElement('textarea');a.value=v;a.style.position='fixed';a.style.opacity=0;document.body.appendChild(a);a.focus();a.select();a.setSelectionRange(0,9999);var ok=false;try{ok=document.execCommand('copy')}catch(x){}a.remove();if(ok){e.target.textContent=t('Copied','کپی شد');setTimeout(function(){e.target.textContent=t('Copy','کپی')},1500)}});
var L=document.getElementById('light');function say(k,a,b){L.className='card '+k;L.querySelector('b').textContent=a;L.querySelector('small').textContent=b}
function check(){var x=new XMLHttpRequest();x.timeout=4000;x.open('GET','http://carbon.share/ok?'+Date.now());x.onload=function(){var v=false;try{v=JSON.parse(x.responseText).vpn}catch(e){}v?say('on',t('This device uses the VPN','این دستگاه به VPN وصل است'),t('You can close this page.','می‌توانید این صفحه را ببندید.')):say('warn',t('The VPN on the phone is off','VPN گوشی خاموش است'),t('Turn it on in Carbon.','در کربن روشنش کنید.'))};x.onerror=x.ontimeout=function(){say('',t('Not connected yet','هنوز وصل نیست'),t('Do these steps once; this light turns green.','این مراحل را یک بار انجام دهید؛ این چراغ سبز می‌شود.'))};x.send()}check();setInterval(check,4000);
</script></body></html>"""
}
