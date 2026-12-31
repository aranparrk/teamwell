package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.company.CompanyRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.ops.dto.CompanyDetailResponse;
import com.teamwell.backend.ops.dto.CompanyUpdateRequest;
import com.teamwell.backend.ops.dto.CompanyUpdateResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 운영자의 기업 상세 조회와 정보 수정(API-OPS-008, 009).
 */
@Service
@RequiredArgsConstructor
public class OpsCompanyDetailService {

    private final OpsCompanyReader reader;
    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final CompanyInvitationRepository invitationRepository;
    private final InvitationTokenProvider tokenProvider;

    /**
     * 기업 상세를 조회한다.
     *
     * @throws BusinessException 404 RESOURCE_NOT_FOUND: 없는 기업
     */
    @Transactional(readOnly = true)
    public CompanyDetailResponse getDetail(Long companyId) {
        return findDetail(companyId);
    }

    /**
     * 보낸 항목만 수정한다. 초대 이메일이 바뀌면 쓰지 않은 링크를 취소하고 미발송 상태로 돌리며, 메일은 보내지 않는다.
     * 격리 수준은 재발송과 같다. 잠금을 얻은 뒤 앞 요청이 저장한 값이 보여야 한다.
     *
     * @throws BusinessException 400 VALIDATION_FAILED: 수정할 항목이 없음,
     *                           404 RESOURCE_NOT_FOUND: 없는 기업,
     *                           409 INVALID_STATE: 가입 완료 후 사업자등록번호·최초 담당자 정보 수정,
     *                           409 DUPLICATE_RESOURCE: 다른 기업이 쓰는 사업자등록번호
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CompanyUpdateResponse update(Long companyId, CompanyUpdateRequest request, AuthenticatedAccount operator) {
        if (request.hasNoChanges()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "수정할 항목을 하나 이상 입력해 주세요.");
        }

        // 가입·재발송과 같은 순서(담당자 명부 → 기업)로 잠가야 서로 기다리며 멈추지 않는다.
        // 잠그지 않으면 그사이 발급된 기업코드를 빈 값으로 덮어쓸 수 있다.
        Employee firstAdmin = invitationRepository.findFirstAdminEmployeeId(companyId)
                .flatMap(employeeRepository::findByIdForUpdate)
                .orElse(null);
        Company company = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));

        if (request.businessNumber() != null || request.changesFirstAdmin()) {
            requireBeforeSignup(company, firstAdmin);
        }
        if (request.companyName() != null) {
            company.changeName(request.companyName());
        }
        if (request.businessNumber() != null) {
            changeBusinessNumber(company, request.businessNumber().replace("-", ""));
        }
        if (request.changesFirstAdmin()) {
            changeFirstAdmin(firstAdmin, request, operator);
        }
        // 응답의 상태는 조회 쿼리로 계산하므로 바뀐 값을 먼저 DB에 보낸다.
        companyRepository.flush();

        CompanyDetailResponse detail = findDetail(companyId);
        return new CompanyUpdateResponse(detail.companyId(), detail.companyName(),
                detail.firstAdmin() == null ? null : detail.firstAdmin().email(),
                detail.invitationStatus(), detail.signupStatus());
    }

    private CompanyDetailResponse findDetail(Long companyId) {
        return reader.findDetail(companyId, LocalDateTime.now(ZoneOffset.UTC))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private void requireBeforeSignup(Company company, Employee firstAdmin) {
        if (company.getCompanyCode() != null
                || (firstAdmin != null && accountRepository.existsByEmployeeId(firstAdmin.getId()))) {
            throw new BusinessException(ErrorCode.INVALID_STATE,
                    "최초 담당자가 가입을 완료한 기업은 기업명만 수정할 수 있습니다.");
        }
    }

    private void changeBusinessNumber(Company company, String businessNumber) {
        if (companyRepository.existsByBusinessRegistrationNoAndIdNot(businessNumber, company.getId())) {
            throw duplicateBusinessNumber();
        }
        company.changeBusinessRegistrationNo(businessNumber);
        try {
            companyRepository.saveAndFlush(company);
        } catch (DataIntegrityViolationException ex) {
            // 확인한 직후 다른 요청이 같은 번호를 먼저 저장한 경우다.
            if (OpsCompanyService.isDuplicateBusinessNumber(ex)) {
                throw duplicateBusinessNumber();
            }
            throw ex;
        }
    }

    private void changeFirstAdmin(Employee firstAdmin, CompanyUpdateRequest request, AuthenticatedAccount operator) {
        if (firstAdmin == null) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "최초 담당자 초대 정보가 없습니다.");
        }
        firstAdmin.updateProfile(
                request.firstAdminEmployeeNo() == null ? firstAdmin.getEmployeeNo() : request.firstAdminEmployeeNo(),
                request.firstAdminName() == null ? firstAdmin.getName() : request.firstAdminName(),
                firstAdmin.getPhoneNumber(), firstAdmin.getWorkEmail(), firstAdmin.getBirthDate(),
                firstAdmin.getGender(), firstAdmin.getDepartment(), firstAdmin.getJobTitle(),
                firstAdmin.getJoinedOn());
        if (request.firstAdminEmail() != null) {
            changeInvitationEmail(firstAdmin, request.firstAdminEmail().trim().toLowerCase(Locale.ROOT), operator);
        }
    }

    private void changeInvitationEmail(Employee firstAdmin, String email, AuthenticatedAccount operator) {
        List<CompanyInvitation> history = invitationRepository.findByEmployeeIdOrderByIdAsc(firstAdmin.getId());
        if (history.getLast().getEmail().equals(email)) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        history.stream()
                .filter(i -> i.getUsedAt() == null && i.getRevokedAt() == null)
                .forEach(i -> i.revoke(now));

        // 초대 이메일은 초대 행에만 저장된다. 이전 주소로 보낸 기록을 고치지 않도록, 새 주소는 취소된 행으로 남긴다.
        // 재발송은 가장 최근 행의 이메일로 보낸다. 토큰은 아무에게도 전달하지 않아 쓸 수 없다.
        Account operatorAccount = accountRepository.findById(operator.accountId())
                .orElseThrow(() -> new IllegalStateException("인증된 운영자 계정을 찾을 수 없습니다."));
        CompanyInvitation unsent = new CompanyInvitation(firstAdmin, operatorAccount, email,
                tokenProvider.hashToken(tokenProvider.generateToken()), now);
        unsent.revoke(now);
        invitationRepository.save(unsent);
    }

    private static BusinessException duplicateBusinessNumber() {
        return new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "이미 등록된 사업자등록번호입니다.");
    }
}
