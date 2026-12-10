package elm.alert.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.time.LocalDateTime;

/** 告警规则：对哪一类接口、按什么指标、在多大窗口内、超过多少就告警。 */
@Data
@TableName("alert_rules")
public class AlertRule {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    /** 指标编码，取值由 {@link elm.alert.evaluate.AlertEvaluator#metric()} 声明。 */
    private String metric;

    /** Ant 风格接口路径，例如 /api/v1/orders/**。 */
    private String endpointPattern;

    private Double threshold;

    private Integer windowSeconds;

    /** 同一规则同一接口的重复告警抑制时长。 */
    private Integer silenceSeconds;

    /** {@link elm.alert.domain.AlertSeverity} 的枚举名。 */
    private String severity;

    /** 通知渠道，逗号分隔，例如 LOG,WEBHOOK。 */
    private String channels;

    private Boolean enabled;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
