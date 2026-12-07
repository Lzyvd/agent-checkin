package com.agentcheckin.app;

import java.util.ArrayList;
import java.util.List;

/** 内置的六个平台预设。地址可在应用内按实际页面「校准」。 */
public final class Repo {

    /**
     * 通用签到动作：在页面里找最像「签到 / 领取」的按钮并点击。
     * 返回 {c:true} 表示点到了，{c:false} 表示没找到。
     */
    public static final String GENERIC_ACTION =
            "(function(){try{"
                    + "var kw=['立即签到','每日签到','去签到','签到','立即领取','领取奖励','领取','打卡',"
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
                    + "'领取成功','已领取','今日已领取','明天再来','今日已领'];"
                    + "for(var i=0;i<ok.length;i++){if(t.indexOf(ok[i])>=0)"
                    + "return JSON.stringify({s:'OK',m:ok[i]});}"
                    + "var loginRe=/(密码登录|验证码登录|扫码登录|手机号登录|登录.注册|立即登录|sign in|log in|signin)/i;"
                    + "if(loginRe.test(raw))return JSON.stringify({s:'LOGIN',m:'需要登录'});"
                    + "if(/login|signin|passport|auth/i.test(location.href)&&t.length<800)"
                    + "return JSON.stringify({s:'LOGIN',m:'需要登录'});"
                    + "if(t.length<40)return JSON.stringify({s:'LOGIN',m:'页面为空'});"
                    + "return JSON.stringify({s:'NONE',m:''});"
                    + "}catch(e){return JSON.stringify({s:'ERR',m:''+e});}})();";

    private Repo() {
    }

    public static List<Service> defaults() {
        List<Service> l = new ArrayList<>();

        l.add(new Service(
                "workbuddy", "WorkBuddy 加油站", "WB", "积分",
                0xFF1A73E8,
                "https://www.workbuddy.cn/",
                "https://www.workbuddy.cn/",
                "登录后进入「加油站 / 积分」页，把当前页设为签到页"));

        l.add(new Service(
                "trae", "Trae 每日积分", "TR", "每日",
                0xFF16A34A,
                "https://www.trae.cn/",
                "https://www.trae.cn/",
                "登录后打开积分中心，领取当日额度"));

        l.add(new Service(
                "qoder", "Qoder", "QD", "额度",
                0xFF6366F1,
                "https://qoder.com/",
                "https://qoder.com/",
                "登录后进入账户 / 用量页签到"));

        l.add(new Service(
                "doubao", "豆包工作", "DB", "积分",
                0xFF4E6EF2,
                "https://www.doubao.com/",
                "https://www.doubao.com/",
                "登录后在「工作 / 我的」里找每日领取入口"));

        l.add(new Service(
                "qianwen", "千万办公", "QW", "每日",
                0xFFFF6A00,
                "https://www.qianwen.com/",
                "https://www.qianwen.com/",
                "登录后打开办公版积分页签到"));

        l.add(new Service(
                "minimax", "MiniMax Code", "MM", "额度",
                0xFFF05A28,
                "https://platform.minimax.cn/",
                "https://platform.minimax.cn/",
                "登录后进入控制台的权益 / 额度页领取"));

        return l;
    }
}
