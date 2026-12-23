package com.teamwell.backend.examsubmission;

import org.springframework.core.io.Resource;

/**
 * 결과지 원본 PDF 저장소. PDF를 서버 폴더에 둘지 외부 저장소(S3 등)에 둘지 팀에서 아직 정하지 않아
 * 인터페이스로 분리했다. 저장 방식이 정해지면 구현체만 바꾼다.
 */
public interface PdfStorage {

    /**
     * 저장 위치(pdf_storage_key)에 있는 PDF를 읽는다.
     *
     * @param storageKey exam_submissions.pdf_storage_key
     * @return 읽을 수 있는 PDF 자원
     * @throws PdfStorageException 키가 저장소 밖을 가리키거나 파일이 없거나 읽을 수 없을 때
     */
    Resource load(String storageKey);
}
