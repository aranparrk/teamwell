package com.teamwell.backend.examsubmission;

import org.springframework.core.io.InputStreamSource;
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

    /**
     * PDF를 새 위치에 저장한다. 이미 있는 파일을 덮어쓰지 않는다.
     *
     * @param pdf 저장할 PDF 내용
     * @return 저장 위치(pdf_storage_key). 누구의 결과지인지 알 수 있는 값은 넣지 않는다.
     * @throws PdfStorageException 저장소를 쓸 수 없을 때. 쓰다 만 파일은 남기지 않는다.
     */
    String store(InputStreamSource pdf);

    /**
     * 저장한 PDF를 지운다. 이미 없으면 아무 일도 하지 않는다.
     *
     * @throws PdfStorageException 키가 저장소 밖을 가리키거나 지울 수 없을 때
     */
    void delete(String storageKey);
}
