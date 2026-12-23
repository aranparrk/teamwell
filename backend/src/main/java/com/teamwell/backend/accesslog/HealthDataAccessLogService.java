package com.teamwell.backend.accesslog;

import java.net.InetAddress;
import java.net.UnknownHostException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 건강정보 열람 기록을 남긴다. 상세·원본 PDF를 보여 주기 전에 먼저 부르고,
 * 저장에 실패하면 예외를 그대로 던져 내용도 돌려주지 않게 한다(COM-07, HEALTH 명세 2.1).
 * 여러 화면(결과지·사후관리·안내)이 함께 쓰는 공통 서비스다.
 */
@Service
public class HealthDataAccessLogService {

    private final HealthDataAccessLogRepository repository;

    public HealthDataAccessLogService(HealthDataAccessLogRepository repository) {
        this.repository = repository;
    }

    /**
     * 열람 기록을 한 줄 저장한다.
     *
     * @param sourceIp 요청을 보낸 곳의 IP 문자열. 프록시(nginx) 뒤에서는 프록시 주소가 올 수 있다.
     * @throws IllegalStateException IP를 해석하지 못했을 때. 기록이 없으면 열람도 막아야 하므로 삼키지 않는다.
     */
    @Transactional
    public void record(Long companyId, Long actorAccountId, Long subjectEmployeeId, Long examSubmissionId,
            String sourceIp, AccessType accessType) {
        repository.saveAndFlush(new HealthDataAccessLog(
                companyId, actorAccountId, subjectEmployeeId, examSubmissionId, toBytes(sourceIp), accessType));
    }

    private byte[] toBytes(String sourceIp) {
        try {
            // 요청의 원격 주소는 항상 숫자 주소라 이름 조회(DNS)는 일어나지 않는다.
            return InetAddress.getByName(sourceIp).getAddress();
        } catch (UnknownHostException | RuntimeException e) {
            throw new IllegalStateException("열람 기록용 IP 주소를 해석하지 못했습니다.", e);
        }
    }
}
