package elm.alert.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

import java.time.LocalDateTime;

/** 一条已经产生的告警，保存触发时的观测值与阈值，事后回看不会被规则改动影响。 */
@Data
@TableName("alert_events")
public class AlertEvent {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long ruleId;

    private String ruleName;

    private String metric;

    private String endpoint;

    private String severity;

    private Double observedValue;

    private Double threshold;

    private String message;

    private String channels;

    private Boolean notified;

    private String status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
