package com.demo.daniel.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 邮件业务侧配置。连接参数(host/端口/账号)仍走 spring.mail,这里只放自己的开关和限制
 */
@Component
@ConfigurationProperties(prefix = "demo.mail")
@Data
public class MailProperties {

    /**
     * 关掉后接口直接拒绝,不再去连 SMTP,便于本地没网时启动
     */
    private boolean enabled = true;

    /**
     * 收件人邮箱里看到的发件人名称
     */
    private String fromName = "管理系统";

    /**
     * 单次发送的收件人+抄送上限,防止被当群发器用
     */
    private int maxRecipients = 20;
}
