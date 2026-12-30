package com.teamwell.backend.employee;

import java.util.List;

public record EmployeeExcelValidationResponse(
        int totalCount,
        int validCount,
        int invalidCount,
        List<EmployeeExcelRowError> errors) {
}
