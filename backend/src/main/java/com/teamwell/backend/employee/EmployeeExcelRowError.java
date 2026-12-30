package com.teamwell.backend.employee;

import java.util.List;

public record EmployeeExcelRowError(int rowNumber, String employeeNo, List<FieldError> errors) {

    public record FieldError(String field, String reason) {
    }
}
