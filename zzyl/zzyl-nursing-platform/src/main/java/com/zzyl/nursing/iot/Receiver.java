package com.zzyl.nursing.iot;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * 报警规则中可选接收人员的编号和姓名。
 *
 * @author zzyl
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Receiver
{
    private Long id;
    private String name;
}
