package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.teamwell.backend.ops.OpsCompanyReader.ListFilter;
import com.teamwell.backend.ops.dto.CompanyPageResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 운영자의 기업 목록 조회(API-OPS-007).
 */
@Service
@RequiredArgsConstructor
public class OpsCompanyListService {

    private final OpsCompanyReader reader;

    /**
     * 기업 목록을 최근 등록순으로 조회한다. 결과가 없으면 빈 목록을 돌려준다.
     *
     * @param keyword 기업명·기업코드·사업자등록번호 검색어. 비어 있으면 전체
     * @param inviteStatus status가 INVITE_REQUIRED일 때만 적용하고, 다른 status면 무시한다
     */
    @Transactional(readOnly = true)
    public CompanyPageResponse list(String keyword, CompanyStatusFilter status, InviteStatusFilter inviteStatus,
            int page, int size) {
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.strip();
        ListFilter filter = new ListFilter(normalizedKeyword, toBusinessNumberKeyword(normalizedKeyword),
                status, inviteStatus, LocalDateTime.now(ZoneOffset.UTC));

        long totalCount = reader.count(filter);
        return new CompanyPageResponse(reader.findPage(filter, page, size), page, size, totalCount,
                Math.toIntExact(Math.ceilDiv(totalCount, size)));
    }

    // DB에는 숫자만 저장되므로 하이픈을 뺀다. 숫자가 아닌 글자가 있으면 사업자등록번호로 찾지 않는다.
    private static String toBusinessNumberKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String digits = keyword.replace("-", "");
        return digits.matches("[0-9]+") ? digits : null;
    }
}
