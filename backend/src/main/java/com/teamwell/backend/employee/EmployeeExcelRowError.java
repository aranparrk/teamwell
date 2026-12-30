package com.teamwell.backend.employee;

public record EmployeeExcelRowError(int rowNumber, String field, String code, String message) {
}
