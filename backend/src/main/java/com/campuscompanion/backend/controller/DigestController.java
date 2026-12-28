package com.campuscompanion.backend.controller;

import com.campuscompanion.backend.service.DigestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/digest")
public class DigestController {
    private final DigestService digest;

    public record Digest(String text) {}

    public DigestController(DigestService digest) {
        this.digest = digest;
    }

    @GetMapping
    public Digest getDigest(@RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return new Digest(digest.forDate(date));
    }
}
