package elm.agent;

/**
 * 平台规则知识库的结构化语义切片。
 *
 * @param id 稳定证据编号，例如 {@code rule:wallet_overdraft} 或长节拆分后的 {@code rule:wallet_overdraft#1}
 * @param topic 归属的规则主题标识
 * @param breadcrumb Markdown 标题层级路径，例如 {@code 虚拟钱包与透支规则 > VIP 透支计息与还款}
 * @param content 切片正文（供工具返回与评测证据核对）
 * @param contextualText 注入标题层级前缀后的向量化文本，例如 {@code 【虚拟钱包与透支规则 > VIP 透支计息与还款】正文}
 */
public record RuleChunk(
        String id,
        String topic,
        String breadcrumb,
        String content,
        String contextualText) {}
