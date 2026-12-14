package com.agentcheckin.app;

import java.util.ArrayList;
import java.util.List;

/** 四个平台的内置配置：登录页、签到接口、以及「只能靠打开页面完成」的标记。 */
public final class Repo {

    /** 抓取页面存储：localStorage 记 L:，sessionStorage 记 S:，另带页面实际使用的 Authorization。 */
    public static final String STORAGE_JS =
            "(function(){var o={};"
                    + "try{for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);"
                    + "var v=localStorage.getItem(k);if(v&&v.length<6000)o['L:'+k]=v;}}catch(e){}"
                    + "try{for(var i=0;i<sessionStorage.length;i++){var k=sessionStorage.key(i);"
                    + "var v=sessionStorage.getItem(k);if(v&&v.length<6000)o['S:'+k]=v;}}catch(e){}"
                    + "var hk='';try{hk=window.__ac_tk||sessionStorage.getItem('__ac_hk')||'';}catch(e){}"
                    + "try{return JSON.stringify({kv:o,hk:hk,ua:navigator.userAgent,href:location.href});}"
                    + "catch(e){return '{}';}})();";

    /**
     * 在页面里挂钩 fetch / XMLHttpRequest，记录页面自己发请求时用的 Authorization。
     * 很多站点把登录令牌放在内存或 IndexedDB 里，页面存储抓不到，但请求头一定带得上。
     */
    public static final String HOOK_JS =
            "(function(){try{if(window.__acHk)return 'ok';window.__acHk=1;"
                    + "function save(v){try{if(!v)return;var s=''+v;"
                    + "if(s.indexOf('Bearer ')==0)s=s.substring(7);"
                    + "if(s.length<12||s.length>4096)return;"
                    + "sessionStorage.setItem('__ac_hk',s);window.__ac_tk=s;}catch(e){}}"
                    + "var of=window.fetch;"
                    + "if(of){window.fetch=function(a,b){try{var h=b&&b.headers;if(h){"
                    + "var v=(typeof h.get==='function')"
                    + "?(h.get('Authorization')||h.get('authorization'))"
                    + ":(h['Authorization']||h['authorization']);"
                    + "if(v)save(v);}}catch(e){}"
                    + "return of.apply(this,arguments);};}"
                    + "try{var op=XMLHttpRequest.prototype.setRequestHeader;"
                    + "XMLHttpRequest.prototype.setRequestHeader=function(k,v){try{"
                    + "if(k&&(''+k).toLowerCase()==='authorization')save(v);}catch(e){}"
                    + "return op.apply(this,arguments);};}catch(e){}"
                    + "return 'ok';}catch(e){return 'err';}})();";

    /** 读取页面里捕获到的 Authorization（可能为空）。 */
    public static final String TOKEN_JS =
            "(function(){try{return window.__ac_tk||sessionStorage.getItem('__ac_hk')||'';}"
                    + "catch(e){return '';}})();";

    /** 在页面里找最像「签到 / 领取」的按钮并点击。 */
    public static final String CLICK_JS =
            "(function(){try{"
                    + "var kw=['立即签到','每日签到','去签到','签到','立即领取','领取奖励','领取','打卡','立即体验',"
                    + "'check in','check-in','claim','collect'];"
                    + "var sel='button,a,[role=button],div[class*=btn],div[class*=Btn],"
                    + "div[class*=button],span[class*=btn],span[class*=Btn]';"
                    + "var n=document.querySelectorAll(sel),hit=null;"
                    + "for(var i=0;i<n.length;i++){var e=n[i];"
                    + "var t=(e.innerText||e.textContent||'').replace(/[\\s\\u00a0]+/g,'').trim();"
                    + "if(!t||t.length>12)continue;"
                    + "for(var k=0;k<kw.length;k++){"
                    + "if(t.toLowerCase().indexOf(kw[k])>=0){var r=e.getBoundingClientRect();"
                    + "if(r.width>2&&r.height>2){hit=e;break;}}}"
                    + "if(hit)break;}"
                    + "if(!hit)return JSON.stringify({c:false});"
                    + "try{hit.scrollIntoView({block:'center'});}catch(x){}"
                    + "try{hit.click();}catch(x){}"
                    + "return JSON.stringify({c:true,t:(hit.innerText||'').trim()});"
                    + "}catch(e){return JSON.stringify({c:false,e:''+e});}})();";

    /** 结果判定：先看成功文案，再看是否停在登录页。 */
    public static final String VERIFY_JS =
            "(function(){try{"
                    + "var raw=document.body?document.body.innerText:'';"
                    + "var t=raw.replace(/[\\s\\u00a0]+/g,'').toLowerCase();"
                    + "var ok=['签到成功','签到已完成','今日已签到','今日已签','已经签到','已签到',"
                    + "'领取成功','已领取','今日已领取','明天再来','今日已领','已领取过'];"
                    + "for(var i=0;i<ok.length;i++){if(t.indexOf(ok[i])>=0)"
                    + "return JSON.stringify({s:'OK',m:ok[i]});}"
                    + "var loginRe=/(密码登录|验证码登录|扫码登录|手机号登录|立即登录|sign in|log in|signin)/i;"
                    + "if(loginRe.test(raw)&&t.length<2000)return JSON.stringify({s:'LOGIN',m:'需要登录'});"
                    + "if(/login|signin|passport|auth/i.test(location.href)&&t.length<800)"
                    + "return JSON.stringify({s:'LOGIN',m:'需要登录'});"
                    + "if(t.length<40)return JSON.stringify({s:'NONE',m:'页面为空'});"
                    + "return JSON.stringify({s:'NONE',m:''});"
                    + "}catch(e){return JSON.stringify({s:'ERR',m:''+e});}})();";

    /** 抓取积分数字，仅用于把结果写进记录。 */
    public static final String CREDIT_JS =
            "(function(){try{var t=(document.body?document.body.innerText:'').replace(/[\\s\\u00a0]+/g,' ');"
                    + "var m=t.match(/(积分|额度|Credits?)[^0-9]{0,6}([0-9][0-9,.]*)/i);"
                    + "return m?m[2]:'';}catch(e){return '';}})();";

    /** 从页面里读昵称与积分，仅用于「只能打开页面」的平台。 */
    public static final String PROFILE_JS =
            "(function(){try{var name='',credit='';"
                    + "var keys=['nickname','nickName','displayName','userName','username','email','phone'];"
                    + "try{for(var i=0;i<localStorage.length;i++){"
                    + "var v=localStorage.getItem(localStorage.key(i));"
                    + "if(!v||v.length<8||v.charAt(0)!=='{')continue;"
                    + "try{var o=JSON.parse(v);var stack=[o],guard=0;"
                    + "while(stack.length&&guard++<80){var cur=stack.pop();"
                    + "if(!cur||typeof cur!=='object')continue;"
                    + "for(var k in cur){var w=cur[k];"
                    + "if(keys.indexOf(k)>=0&&typeof w==='string'&&w.length>1&&w.length<48){name=w;break;}"
                    + "if(w&&typeof w==='object')stack.push(w);}"
                    + "if(name)break;}}catch(e){}"
                    + "if(name)break;}}catch(e){}"
                    + "var t=(document.body?document.body.innerText:'').replace(/[\\s\\u00a0]+/g,' ');"
                    + "var m=t.match(/(?:剩余|可用|积分|额度|Credits?)[^0-9]{0,8}([0-9][0-9,.]*)/i);"
                    + "if(m)credit=m[1];"
                    + "return JSON.stringify({name:name,credit:credit});"
                    + "}catch(e){return '{}';}})();";

    /**
     * MiniMax Code 的登录态提取。
     * 网页把令牌放在 localStorage 的 _token（有时是带引号的 JSON 串，也可能是 Cookie），
     * 用户资料放在 user_detail_agent（realUserID / op_ticket / nickname）。
     * 直接用固定键名读，避免「按包含 token 匹配」误取到别的键。
     */
    public static final String MM_CRED_JS =
            "(function(){try{\nvar o={token:'',token2:'',uid:'',ticket:'',name:'',href:location.href};\n"
                    + "function clean(v){v=v==null?'':(''+v).trim();\nif(v.length>32)v=v.substring(0,32);\n"
                    + "if(v.indexOf('@')>0||/^1[0-9]{10}$/.test(v))return '';\n"
                    + "if(/^(null|undefined|true|false)$/i.test(v))return '';\nif(v.charAt(0)==='{'||v.charAt(0)==='[')return '';\n"
                    + "return v;}\nfunction tok(v){var s=v==null?'':(''+v).trim();\n"
                    + "if(s.length>1&&s.charAt(0)==='\"'&&s.charAt(s.length-1)==='\"'){try{s=JSON.parse(s);}catch(e){}}\n"
                    + "if(s.indexOf('Bearer ')===0)s=s.substring(7);\nif(s.length<16||s.length>6000)return '';\n"
                    + "if(s.charAt(0)==='{'||s.charAt(0)==='[')return '';\nreturn s;}\n"
                    + "try{o.token=tok(localStorage.getItem('_token'));}catch(e){}\nvar u=null;\n"
                    + "try{u=JSON.parse(localStorage.getItem('user_detail_agent')||'null');}catch(e){}\nif(u&&typeof u==='object'){\n"
                    + "o.uid=''+(u.realUserID||u.real_user_id||u.user_id||u.uid||'');\no.ticket=u.op_ticket?(''+u.op_ticket):'';\n"
                    + "o.name=clean(u.nickname||u.name||u.userName||u.nick_name||'');\n"
                    + "var ut=tok(u.token);\nif(ut&&ut!==o.token){if(!o.token){o.token=ut;}else{o.token2=ut;}}}\n"
                    + "if(!o.token){try{var m=(' '+document.cookie).match(/[; ]_token=([^;]+)/);\n"
                    + "if(m)o.token=tok(decodeURIComponent(m[1]));}catch(e){}}\n"
                    + "if(!o.token){try{for(var i=0;i<localStorage.length;i++){\n"
                    + "var s=tok(localStorage.getItem(localStorage.key(i)));\n"
                    + "if(s&&s.indexOf('eyJ')===0){o.token=s;break;}}}catch(e){}}\n"
                    + "if(!o.uid){try{o.uid=''+(localStorage.getItem('ANONYMOUS_REAL_USER_ID')||'');}catch(e){}}\n"
                    + "return JSON.stringify(o);\n}catch(e){return '{\"err\":1}';}})();";

    /**
     * WorkBuddy 的页面内签到脚本。
     * 在 www.workbuddy.cn 页面上下文里执行，用页面自己的登录态（Bearer 令牌 / Cookie）请求。
     * 结果写到 window.__acr，原生侧轮询读取；文案由原生侧按语言拼，脚本只回传状态与数字。
     */
    public static String wbScript(boolean claim) {
        StringBuilder b = new StringBuilder(6144);
        b.append("(function(){try{\n");
        b.append("window.__acr='';\n");
        b.append("function put(o){try{window.__acr=JSON.stringify(o);}catch(e){}}\n");
        b.append("function num(v){var n=parseFloat(v);return isNaN(n)?0:n;}\n");
        b.append("function deep(o,keys,d){if(!o||typeof o!=='object'||d>5)return '';\n");
        b.append("var k,i;for(i=0;i<keys.length;i++){for(k in o){if(k.toLowerCase()===keys[i]){\n");
        b.append("var v=o[k];if(typeof v==='string'&&v.length)return v;if(typeof v==='number')return ''+v;}}}\n");
        b.append("for(k in o){var w=o[k];if(w&&typeof w==='object'){var r=deep(w,keys,d+1);if(r)return r;}}\n");
        b.append("return '';}\n");
        b.append("function toks(){var out=[],seen={};\n");
        b.append("function add(v){if(v==null)return;var s=(''+v).trim();\n");
        b.append("if(s.length<20||s.length>4096)return;if(s.indexOf('Bearer ')===0)s=s.substring(7);\n");
        b.append("if(seen[s])return;seen[s]=1;out.push(s);}\n");
        b.append("function dig(v,d){if(v==null||d>6)return;\n");
        b.append("if(typeof v==='string'){var s=v.trim();\n");
        b.append("if(s.length>2&&(s.charAt(0)==='{'||s.charAt(0)==='[')){try{dig(JSON.parse(s),d+1);}catch(e){}}\n");
        b.append("return;}\n");
        b.append("if(typeof v!=='object')return;\n");
        b.append("try{if(v.nodeType)return;}catch(e){}\n");
        b.append("for(var k in v){var w;try{w=v[k];}catch(e){continue;}\n");
        b.append("if(typeof w==='string'){\n");
        b.append("if(/token|jwt|credential|ticket|auth/i.test(k)){\n");
        b.append("if(w.charAt(0)==='{'||w.charAt(0)==='[')dig(w,d+1);else add(w);}\n");
        b.append("else if(w.charAt(0)==='{'||w.charAt(0)==='[')dig(w,d+1);}\n");
        b.append("else if(w&&typeof w==='object'){dig(w,d+1);}}}\n");
        b.append("try{var hk=window.__ac_tk||sessionStorage.getItem('__ac_hk');if(hk)add(hk);}catch(e){}\n");
        // 有的站点把令牌写在 Cookie 里（非 HttpOnly），document.cookie 能读到
        b.append("try{var ck=document.cookie||'';var re=/eyJ[A-Za-z0-9_\\-]{8,}\\.[A-Za-z0-9_\\-]{8,}\\.[A-Za-z0-9_\\-]{4,}/g,mm;\n");
        b.append("while((mm=re.exec(ck)))add(mm[0]);}catch(e){}\n");
        b.append("try{for(var i=0;i<localStorage.length;i++){dig(localStorage.getItem(localStorage.key(i)),0);}}catch(e){}\n");
        b.append("try{for(var i=0;i<sessionStorage.length;i++){dig(sessionStorage.getItem(sessionStorage.key(i)),0);}}catch(e){}\n");
        b.append("try{for(var i=0;i<localStorage.length;i++){var v=localStorage.getItem(localStorage.key(i))||'';\n");
        b.append("if(v.length>40&&v.indexOf('eyJ')===0&&v.indexOf('.')>20)add(v);}}catch(e){}\n");
        b.append("try{for(var g in window){if(!g||!/^(store|state|user|auth|config|app|__)/i.test(g))continue;\n");
        b.append("var go;try{go=window[g];}catch(e){continue;}\n");
        b.append("if(go&&typeof go==='object'){try{dig(go,3);}catch(e){}}}}catch(e){}\n");
        b.append("return out;}\n");
        b.append("function req(url,body,tk){var h={'Content-Type':'application/json',\n");
        b.append("'Accept':'application/json, text/plain, */*'};\n");
        b.append("if(tk)h['Authorization']='Bearer '+tk;\n");
        b.append("return fetch(url,{method:'POST',headers:h,body:body||'{}',credentials:'include',cache:'no-store'});}\n");
        b.append("function jbody(r){return r.json().then(function(x){return x;},function(){return null;});}\n");
        b.append("function sumCredit(j){if(!j)return '';var d=j.data||j,pk=d.Packages||d.packages||[];\n");
        b.append("var s=0,any=false;for(var i=0;i<pk.length;i++){var p=pk[i]||{},v=p.CycleRemainCapacity;\n");
        b.append("if(v===undefined||v===null)v=p.cycleRemainCapacity;\n");
        b.append("var n=parseFloat(v);if(!isNaN(n)){s+=n;any=true;}}\n");
        b.append("return any?(''+Math.round(s*10)/10):'';}\n");
        // 昵称：页面登录后会把昵称写进 sessionStorage，账号接口里有更完整的资料
        b.append("var NAME='';\n");
        b.append("function clean(v){v=v?(''+v).trim():'';if(v.length>32)v=v.substring(0,32);\n");
        b.append("if(v.indexOf('@')>0||/^1[0-9]{10}$/.test(v))return '';return v;}\n");
        b.append("try{NAME=clean(sessionStorage.getItem('website-nickname'));}catch(e){}\n");
        b.append("if(!NAME){try{var el=document.querySelector('.user-email');\n");
        b.append("if(el)NAME=clean((el.textContent||'').split('\\n')[0]);}catch(e){}}\n");
        b.append("function accNick(){return fetch('/console/accounts',{credentials:'include',cache:'no-store'})\n");
        b.append(".then(jbody).then(function(j){var d=j&&(j.data||j);var arr=(d&&d.accounts)||d||[];\n");
        b.append("if(!arr||!arr.length)return '';var uid='';\n");
        b.append("try{uid=sessionStorage.getItem('website-userId')||'';}catch(e){}\n");
        b.append("var pick=null,i;for(i=0;i<arr.length;i++){if(uid&&((''+arr[i].uid)===uid)){pick=arr[i];break;}}\n");
        b.append("if(!pick){for(i=0;i<arr.length;i++){if(arr[i]&&arr[i].lastLogin){pick=arr[i];break;}}}\n");
        b.append("if(!pick)pick=arr[0];\n");
        b.append("return clean(pick&&(pick.enterpriseUserName||pick.nickname));\n");
        b.append("}).catch(function(){return '';});}\n");
        b.append("var list=toks();if(!list.length)list=[''];\n");
        b.append("var i=0;\n");
        b.append("function next(){if(i>=list.length){\n");
        b.append("put({s:'login',why:'notoken',name:NAME});return;}\n");
        b.append("var tk=list[i++];\n");
        b.append("req('/billing/meter/checkin-status','{}',tk).then(function(r){\n");
        b.append("if(r.status===401||r.status===403)return next();\n");
        b.append("if(r.status===404){put({s:'fail',why:'404',name:NAME});return;}\n");
        b.append("return r.text().then(function(t){var j=null;try{j=JSON.parse(t);}catch(e){}\n");
        b.append("if(!j||j.error)return next();go(tk,j);});\n");
        b.append("}).catch(function(){next();});}\n");
        b.append("function go(tk,j){var d=j.data||j;\n");
        b.append("var ck=(d.today_checked_in===true||d.todayCheckedIn===true||d.checked_in===true||\n");
        b.append("d.checkedIn===true||d.signed===true||d.is_signed===true||d.todaySigned===true);\n");
        b.append("req('/billing/meter/get-user-resource-summary','{}',tk).then(jbody).catch(function(){return null;})\n");
        b.append(".then(function(sj){var credit=sumCredit(sj);\n");
        b.append("if(!NAME)NAME=clean(deep(sj||{},['nickname','displayname','username'],0));\n");
        b.append("var fin=function(nm){if(ck){put({s:'already',credit:credit,name:nm});return;}\n");
        b.append("if(!").append(claim).append("){put({s:'ok',got:0,credit:credit,name:nm});return;}\n");
        b.append("req('/billing/meter/daily-checkin','{}',tk).then(function(r2){\n");
        b.append("return r2.text().then(function(t2){var j2=null;try{j2=JSON.parse(t2);}catch(e){}\n");
        b.append("if(r2.status===401||r2.status===403){put({s:'login',why:'expired',name:nm});return;}\n");
        b.append("if(!j2){put({s:'fail',why:'http',code:r2.status,name:nm});return;}\n");
        b.append("if(j2.error){put({s:'login',why:'expired',name:nm});return;}\n");
        b.append("var msg=(j2.data&&j2.data.msg)||j2.msg||j2.message||'';\n");
        b.append("if(/已签|已领/.test(msg)){put({s:'already',credit:credit,name:nm});return;}\n");
        b.append("var code=(j2.code===undefined||j2.code===null)?0:j2.code;\n");
        b.append("if(code!==0&&code!==200){put({s:'fail',why:'code',code:code,name:nm});return;}\n");
        b.append("var d2=j2.data||j2;\n");
        b.append("var got=num(d2.credit||d2.today_credit||d2.todayCredits||d2.points||0);\n");
        b.append("put({s:'ok',got:got,credit:credit,name:nm});\n");
        b.append("});}).catch(function(){put({s:'fail',why:'net',name:nm});});};\n");
        b.append("if(NAME)fin(NAME);else accNick().then(function(n){NAME=n||NAME;fin(NAME);});\n");
        b.append("});}\n");
        b.append("next();\n");
        b.append("}catch(e){try{window.__acr=JSON.stringify({s:'fail',why:'script'});}catch(x){}}})();");
        return b.toString();
    }

    /** 平台图标；未收录的返回 0，调用方回退到字母头像。 */
    public static int iconFor(String id) {
        if ("workbuddy".equals(id)) {
            return R.drawable.ic_workbuddy;
        }
        if ("trae".equals(id)) {
            return R.drawable.ic_trae;
        }
        if ("qoder".equals(id) || "qoder-cn".equals(id)) {
            return R.drawable.ic_qoder;
        }
        if ("minimax".equals(id)) {
            return R.drawable.ic_minimax;
        }
        return 0;
    }

    /** 平台简介随语言变化，显示时现取，避免存档把某一种语言固化下来。 */
    public static String hintFor(String id) {
        if ("workbuddy".equals(id)) {
            return Lang.s("每日 100 积分，连签 7 天共 1000");
        }
        if ("trae".equals(id)) {
            return Lang.s("每日 100 积分，月底清零");
        }
        if ("qoder".equals(id) || "qoder-cn".equals(id)) {
            return Lang.s("每日 100 Credits（仅会员）");
        }
        if ("minimax".equals(id)) {
            return Lang.s("每日 400 积分，第 4/7 天 1000");
        }
        return "";
    }

    private Repo() {
    }

    public static List<Service> defaults() {
        List<Service> l = new ArrayList<>();

        // WorkBuddy：登录在官网，签到由页面内脚本完成
        l.add(new Service(
                "workbuddy", "WorkBuddy", "WB", "积分", 0xFF1A73E8,
                "https://www.workbuddy.cn/", "https://www.workbuddy.cn/",
                "https://www.workbuddy.cn", "api", ""));

        // Trae：接口直连（api.trae.cn）
        l.add(new Service(
                "trae", "Trae", "TR", "每日", 0xFF16A34A,
                "https://www.trae.cn/", "https://www.trae.cn/",
                "https://api.trae.cn", "api", ""));

        // MiniMax Code：接口直连（agent.minimax.cn，MD5 签名）
        l.add(new Service(
                "minimax", "MiniMax Code", "MM", "额度", 0xFFF05A28,
                "https://agent.minimax.cn/", "https://agent.minimax.cn/",
                "https://agent.minimax.cn", "api", ""));

        return l;
    }

    /**
     * 默认不出现在「增加账户」里的平台。
     *
     * Qoder 从 2026-11-19 起只对 Pro 试用与个人订阅用户开放每日签到，
     * 免费账号没有入口，所以不摆在外面，需要用户自己从「更多平台」里加，并先看警告。
     * 国际版与国内版是两套完全独立的账号体系与接口域名，这里分开成两个平台。
     */
    public static List<Service> hidden() {
        List<Service> l = new ArrayList<>();
        // 国际版：网页与接口都在 qoder.com / openapi.qoder.sh
        l.add(new Service(
                "qoder", "Qoder Global", "QG", "额度", 0xFF6366F1,
                "https://qoder.com/", "https://qoder.com/",
                "https://openapi.qoder.sh", "api", ""));
        // 国内版：qoder.cn（qoder.com.cn 是同一站点）/ openapi.qoder.com.cn
        l.add(new Service(
                "qoder-cn", "Qoder CN", "QC", "额度", 0xFF1677FF,
                "https://qoder.cn/", "https://qoder.cn/",
                "https://openapi.qoder.com.cn", "api", ""));
        return l;
    }

    /** 全部内置平台（含默认隐藏的），用于识别存档、迁移与添加账号。 */
    public static List<Service> all() {
        List<Service> l = new ArrayList<>(defaults());
        l.addAll(hidden());
        return l;
    }
}
