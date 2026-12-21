package com.campus.sports.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DashboardReport(LocalDate fromDate, LocalDate toDate,
                              Long venueId, List<State> states, List<Bucket> bookings, List<Court> courts, List<Recent> latest,
                              Finance finance, Long newStudents) {
    public record State(String status, long total) {}
    public record Bucket(LocalDate day, int startHour, long total) {}
    public record Court(long id, String name, String sport, String image, long total) {}
    public record Finance(BigDecimal receipts, BigDecimal refunds, BigDecimal net) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Recent(String reservationNo, String name, String image, String username,
                         LocalDateTime startTime, LocalDateTime endTime, String status, String attendance, BigDecimal amount) {}
}
