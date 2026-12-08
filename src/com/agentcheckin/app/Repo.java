package com.agentcheckin.app;

import java.util.ArrayList;
import java.util.List;

/** 六个平台的内置配置：登录页、签到接口、以及「只能靠打开页面完成」的标记。 */
public final class Repo {

    /** 抓取页面存储：localStorage 记 L:，sessionStorage 记 S:。 */
    public static final String STORAGE_JS =
            "(function(){var o={};"
                    + "try{for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);"
                    + "var v=localStorage.getItem(k);if(v&&v.length<6000)o['L:'+k]=v;}}catch(e){}"
                    + "try{for(var i=0;i<sessionStorage.length;i++){var k=sessionStorage.key(i);"
                    + "var v=sessionStorage.getItem(k);if(v&&v.length<6000)o['S:'+k]=v;}}catch(e){}"
                    + "try{return JSON.stringify({kv:o,ua:navigator.userAgent,href:location.href});}"
                    + "catch(e){return '{}';}})();";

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

    /** 平台图标；未收录的返回 0，调用方回退到字母头像。 */
    public static int iconFor(String id) {
        if ("workbuddy".equals(id)) {
            return R.drawable.ic_workbuddy;
        }
        if ("trae".equals(id)) {
            return R.drawable.ic_trae;
        }
        if ("qoder".equals(id)) {
            return R.drawable.ic_qoder;
        }
        if ("minimax".equals(id)) {
            return R.drawable.ic_minimax;
        }
        if ("qwenwork".equals(id)) {
            return R.drawable.ic_qwen;
        }
        if ("doubao".equals(id)) {
            return R.drawable.ic_doubao;
        }
        return 0;
    }

    private Repo() {
    }

    public static List<Service> defaults() {
        List<Service> l = new ArrayList<>();

        // WorkBuddy：接口直连（copilot.tencent.com）
        l.add(new Service(
                "workbuddy", "WorkBuddy 加油站", "WB", "积分", 0xFF1A73E8,
                "https://www.workbuddy.cn/app", "https://www.workbuddy.cn/app",
                "https://www.workbuddy.cn", "api",
                "每日 100 积分，连签 7 天共 1000"));

        // Trae：接口直连（api.trae.cn）
        l.add(new Service(
                "trae", "Trae 每日积分", "TR", "每日", 0xFF16A34A,
                "https://www.trae.cn/", "https://www.trae.cn/",
                "https://api.trae.cn", "api",
                "每日 100 积分，月底清零"));

        // Qoder：接口直连（openapi.qoder.com.cn）
        l.add(new Service(
                "qoder", "Qoder", "QD", "额度", 0xFF6366F1,
                "https://qoder.com/", "https://qoder.com/",
                "https://qoder.com", "api",
                "每日 100 Credits"));

        // MiniMax Code：接口直连（agent.minimax.cn，MD5 签名）
        l.add(new Service(
                "minimax", "MiniMax Code", "MM", "额度", 0xFFF05A28,
                "https://agent.minimax.cn/", "https://agent.minimax.cn/",
                "https://agent.minimax.cn", "api",
                "每日 400 积分，第 4/7 天 1000"));

        // 千问办公：每日 0 点服务端自动发放，打开页面即到账
        l.add(new Service(
                "qwenwork", "千问办公", "QW", "每日", 0xFFFF6A00,
                "https://qwenwork.cn/app/", "https://qwenwork.cn/app/",
                "", "visit",
                "每日 100 积分，0 点自动发放"));

        // 豆包工作：网页端仅展示额度，签到入口在桌面端
        l.add(new Service(
                "doubao", "豆包工作", "DB", "积分", 0xFF4E6EF2,
                "https://www.doubao.com/work/", "https://www.doubao.com/work/",
                "", "visit",
                "每日 200 额度，网页端自动发放"));

        return l;
    }
}
