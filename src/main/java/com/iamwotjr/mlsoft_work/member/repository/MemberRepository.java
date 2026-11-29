package com.iamwotjr.mlsoft_work.member.repository;

import com.iamwotjr.mlsoft_work.member.domain.Member;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {

    Optional<Member> findByApiToken(String apiToken);
}
