package org.mag.system.controller;

import cn.dev33.satoken.annotation.SaIgnore;
import cn.hutool.core.util.RandomUtil;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.sms4j.api.SmsBlend;
import org.dromara.sms4j.api.entity.SmsResponse;
import org.dromara.sms4j.core.factory.SmsFactory;
import org.mag.common.constant.GlobalConstants;
import org.mag.common.core.R;
import org.mag.common.core.StringUtils;
import org.mag.framework.core.constant.Constants;
import org.mag.framework.mail.config.properties.MailProperties;
import org.mag.framework.mail.core.MailBuilder;
import org.mag.framework.redis.utils.RedisUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.LinkedHashMap;

/**
 * 短信 / 邮箱验证码面（移植旧栈 ruoyi-admin CaptchaController 的 resource/sms|email code）。
 *
 * <p>短信通过 sms4j 发送（通道由 {@code sms.blends} 配置决定），邮箱通过
 * {@link MailBuilder} 发送（开关由 {@code mail.enabled} 决定）。未配置通道/未开启邮箱时
 * 返回与旧栈一致的失败信封。</p>
 *
 * @author mag-v2
 */
@SaIgnore
@Slf4j
@RestController
@RequestMapping("/resource")
@RequiredArgsConstructor
public class ResourceCodeController {

    private static final String MOBILE_PATTERN = "^1[3-9]\\d{9}$";
    private static final String EMAIL_PATTERN = "^[\\w.%+-]+@[\\w.-]+\\.[A-Za-z]{2,}$";

    private final MailProperties mailProperties;

    @GetMapping("/sms/code")
    public R<Void> smsCode(@RequestParam("phoneNumber") @NotBlank String phoneNumber) {
        if (StringUtils.isBlank(phoneNumber) || !phoneNumber.matches(MOBILE_PATTERN)) {
            return R.fail("请输入正确的手机号！");
        }
        String key = GlobalConstants.CAPTCHA_CODE_KEY + phoneNumber;
        String code = RandomUtil.randomNumbers(4);
        // 验证码模板id 自行处理 (查数据库或写死均可)
        String templateId = "";
        LinkedHashMap<String, String> map = new LinkedHashMap<>(1);
        map.put("code", code);
        SmsResponse smsResponse;
        try {
            SmsBlend smsBlend = SmsFactory.getSmsBlend("config1");
            if (smsBlend == null) {
                log.error("未获取到短信通道 config1，验证码短信发送失败");
                return R.fail("验证码短信发送失败");
            }
            smsResponse = smsBlend.sendMessage(phoneNumber, templateId, map);
        } catch (Exception e) {
            log.error("验证码短信发送异常", e);
            return R.fail("验证码短信发送失败");
        }
        if (smsResponse == null || !smsResponse.isSuccess()) {
            log.error("验证码短信发送异常 => {}", smsResponse);
            Object data = smsResponse == null ? null : smsResponse.getData();
            return R.fail(data == null ? "验证码短信发送失败" : data.toString());
        }
        RedisUtils.setCacheObject(key, code, Duration.ofMinutes(Constants.CAPTCHA_EXPIRATION));
        return R.ok();
    }

    @GetMapping("/email/code")
    public R<Void> emailCode(@RequestParam("email") @NotBlank String email) {
        if (mailProperties.getEnabled() == null || !mailProperties.getEnabled()) {
            return R.fail("当前系统没有开启邮箱功能！");
        }
        if (StringUtils.isBlank(email) || !email.matches(EMAIL_PATTERN)) {
            return R.fail("请输入正确的邮箱地址！");
        }
        String key = GlobalConstants.CAPTCHA_CODE_KEY + email;
        String code = RandomUtil.randomNumbers(4);
        try {
            MailBuilder.of()
                .to(email)
                .subject("验证码")
                .text("您的验证码为：" + code + "，有效期为 " + Constants.CAPTCHA_EXPIRATION + " 分钟，请勿泄露给他人。")
                .send();
        } catch (Exception e) {
            log.error("验证码邮件发送异常", e);
            return R.fail(e.getMessage() == null ? "验证码邮件发送失败" : e.getMessage());
        }
        RedisUtils.setCacheObject(key, code, Duration.ofMinutes(Constants.CAPTCHA_EXPIRATION));
        return R.ok();
    }
}
