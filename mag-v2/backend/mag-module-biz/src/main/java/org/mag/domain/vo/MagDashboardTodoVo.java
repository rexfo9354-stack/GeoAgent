package org.mag.domain.vo;

import lombok.Data;

@Data
public class MagDashboardTodoVo {

    private String id;
    private String text;
    private String color;
    private String actionView;
    private String actionFilter;
    private Boolean done;
}
