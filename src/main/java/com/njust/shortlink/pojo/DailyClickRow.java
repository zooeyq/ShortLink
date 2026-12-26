package com.njust.shortlink.pojo;

import lombok.Data;

import java.time.LocalDate;

@Data
public class DailyClickRow {
    private LocalDate accessDate;
    private Long clicks;
}
