package com.team14.re_view;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class ReViewApplication {

	public static void main(String[] args) {
		// 서버(EC2 기본 UTC)와 상관없이 LocalDate.now()와 @PastOrPresent의 "오늘"을 한국 날짜로
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
		SpringApplication.run(ReViewApplication.class, args);
	}

}
