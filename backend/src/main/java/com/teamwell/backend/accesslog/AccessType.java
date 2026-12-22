package com.teamwell.backend.accesslog;

/**
 * 건강정보 열람 종류(health_data_access_logs.access_type).
 */
public enum AccessType {
    /** 결과지 상세 열람 */
    VIEW_RESULT,
    /** 원본 PDF를 화면에서 열람 */
    VIEW_PDF,
    /** 원본 PDF 내려받기 */
    DOWNLOAD_PDF
}
