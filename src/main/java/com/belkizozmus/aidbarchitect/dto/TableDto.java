package com.belkizozmus.aidbarchitect.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TableDto {
    private String tableName;
    private List<ColumnDto> columns;
}