package com.teamwell.backend.employee;

import java.util.List;

public record EmployeeExcelRegistrationResponse(int totalCount, int successCount, int failureCount,
        List<EmployeeExcelRowError> errors) {
}
