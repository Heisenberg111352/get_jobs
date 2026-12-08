package com.getjobs.application.init;

import com.getjobs.application.service.ConfigService;
import io.github.cdimascio.dotenv.Dotenv;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 把外部环境里的 AI / 推送配置灌进 config 表。
 *
 * <p>config 表如果完全依赖前端手工填写，换机器或清库后都得重填一遍。
 * 这里在启动时读取 {@code .env} 和进程环境变量（优先级：.env &gt; 环境变量/启动参数），
 * 只在数据库里<strong>缺少该键</strong>时写入，因此前端改过的值不会被覆盖。</p>
 *
 * <p>支持的键：BASE_URL、API_KEY、MODEL、HOOK_URL、BOT_IS_SEND，与前端「环境配置」页面一致。</p>
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
public class RuntimeConfigSeedInitializer implements CommandLineRunner {

    private static final List<String> KEYS = List.of("BASE_URL", "API_KEY", "MODEL", "HOOK_URL", "BOT_IS_SEND");

    private final ConfigService configService;
    private final Environment environment;

    @Override
    public void run(String... args) {
        Dotenv dotenv;
        try {
            dotenv = Dotenv.configure().ignoreIfMissing().load();
        } catch (Exception e) {
            log.debug("未加载 .env：{}", e.getMessage());
            dotenv = null;
        }

        int seeded = 0;
        for (String key : KEYS) {
            try {
                if (configService.getConfigByKey(key) != null) {
                    continue;
                }
                String value = dotenv == null ? null : dotenv.get(key);
                if (value == null || value.isBlank()) {
                    value = environment.getProperty(key);
                }
                if (value == null || value.isBlank()) {
                    continue;
                }
                if (configService.updateConfig(key, value)) {
                    seeded++;
                }
            } catch (Exception e) {
                log.warn("写入环境配置 {} 失败：{}", key, e.getMessage());
            }
        }
        if (seeded > 0) {
            log.info("已从 .env / 环境变量导入 {} 项 AI 与推送配置（重启后自动恢复）", seeded);
        }
    }
}
