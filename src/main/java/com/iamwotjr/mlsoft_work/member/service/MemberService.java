package com.iamwotjr.mlsoft_work.member.service;

import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import com.iamwotjr.mlsoft_work.member.domain.Member;
import com.iamwotjr.mlsoft_work.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberRepository memberRepository;

    public Member authenticate(String apiToken) {
        if (apiToken == null || apiToken.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "유효한 인증 토큰이 필요합니다.");
        }
        return memberRepository.findByApiToken(apiToken)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "등록되지 않은 인증 토큰입니다."));
    }
}
