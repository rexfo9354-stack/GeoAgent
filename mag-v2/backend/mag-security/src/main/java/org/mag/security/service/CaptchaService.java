package org.mag.security.service;

import lombok.RequiredArgsConstructor;
import org.mag.common.constant.GlobalConstants;
import org.mag.common.core.exception.ServiceException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 图形验证码：算术题 + Redis 2 分钟有效。
 *
 * @author mag-v2
 */
@Service
@RequiredArgsConstructor
public class CaptchaService {

    private final StringRedisTemplate redis;

    public Map<String, String> generate() {
        int a = ThreadLocalRandom.current().nextInt(1, 20);
        int b = ThreadLocalRandom.current().nextInt(1, 20);
        String answer = String.valueOf(a + b);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        redis.opsForValue().set(
            GlobalConstants.CAPTCHA_CODE_KEY + uuid,
            answer,
            Duration.ofMinutes(2));

        Map<String, String> data = new LinkedHashMap<>();
        data.put("uuid", uuid);
        data.put("img", render(" " + a + " + " + b + " = ?"));
        return data;
    }

    public void validate(String code, String uuid) {
        if (code == null || uuid == null || code.isBlank()) {
            throw new ServiceException("验证码不能为空");
        }
        String key = GlobalConstants.CAPTCHA_CODE_KEY + uuid;
        String answer = redis.opsForValue().get(key);
        redis.delete(key);
        if (answer == null) {
            throw new ServiceException("验证码已失效，请刷新");
        }
        if (!answer.equalsIgnoreCase(code.trim())) {
            throw new ServiceException("验证码错误");
        }
    }

    private String render(String text) {
        int w = 120;
        int h = 40;
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setFont(new Font("Arial", Font.BOLD, 24));
        g.setColor(new Color(40, 80, 160));
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 6; i++) {
            g.setStroke(new BasicStroke(1.5f));
            g.drawLine(r.nextInt(w), r.nextInt(h), r.nextInt(w), r.nextInt(h));
        }
        g.drawString(text, 10, 28);
        g.dispose();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            throw new ServiceException("验证码生成失败");
        }
    }
}