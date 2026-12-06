package com.spendsense.backend.service.impl;

import java.time.Instant;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import com.spendsense.backend.dto.request.CsvMappingRequest;
import com.spendsense.backend.dto.response.CsvPreviewResponse;
import com.spendsense.backend.dto.response.CsvPreviewResponse.Summary;
import com.spendsense.backend.exception.ResourceNotFoundException;
import com.spendsense.backend.service.CsvImportService;
import com.spendsense.backend.service.CurrentUserProvider;

@Service
public class CsvImportServiceImpl implements CsvImportService {
    private static class Session {
        final UUID owner;
        final Instant expiresAt;
        final CsvParser.Parsed csv;
        volatile CsvPreviewResponse preview;
        Session(UUID owner, CsvParser.Parsed csv, Instant now) { this.owner = owner; this.csv = csv; this.expiresAt = now.plus(Duration.ofMinutes(30)); }
    }
    private final ConcurrentHashMap<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final Clock clock;
    private final CurrentUserProvider user;
    private final CsvParser parser;
    private final CsvPreviewMapper mapper;
    public CsvImportServiceImpl(CurrentUserProvider user, CsvParser parser, CsvPreviewMapper mapper, Clock clock) {
        this.user = user; this.parser = parser; this.mapper = mapper; this.clock = clock;
    }
    public CsvPreviewResponse upload(MultipartFile file) {
        UUID owner = user.getCurrentUser().getId();
        var csv = parser.parse(file);
        synchronized (sessions) {
            cleanup();
            if (sessions.size() >= 20 || sessions.values().stream().filter(s -> s.owner.equals(owner)).count() >= 5) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Cancel an earlier preview or wait for expiry");
            }
            UUID id = UUID.randomUUID();
            Session session = new Session(owner, csv, clock.instant());
            session.preview = new CsvPreviewResponse(id, "UPLOADED", session.expiresAt, csv.headers(),
                    csv.rows().stream().limit(5).toList(), new Summary(csv.rows().size(), 0, 0, 0, 0), List.of());
            sessions.put(id, session);
            return session.preview;
        }
    }
    public CsvPreviewResponse preview(UUID id) { return owned(id).preview; }
    public CsvPreviewResponse map(UUID id, CsvMappingRequest mapping) {
        Session session = owned(id);
        var rows = mapper.map(session.csv, mapping);
        int invalid = (int) rows.stream().filter(r -> r.status().equals("INVALID")).count();
        int duplicates = (int) rows.stream().filter(r -> r.status().equals("DUPLICATE_CANDIDATE")).count();
        int review = (int) rows.stream().filter(r -> r.status().equals("NEEDS_REVIEW")).count();
        var result = new CsvPreviewResponse(id, "PREVIEWED", session.expiresAt, session.csv.headers(),
                session.preview.sampleRows(), new Summary(rows.size(), rows.size()-invalid-duplicates-review, invalid, duplicates, review), rows);
        session.preview = result;
        return result;
    }
    public void cancel(UUID id) { Session session = owned(id); sessions.remove(id, session); }
    private Session owned(UUID id) {
        UUID owner = user.getCurrentUser().getId();
        cleanup();
        Session session = sessions.get(id);
        if (session == null || !session.owner.equals(owner)) throw new ResourceNotFoundException("Import preview not found or expired");
        return session;
    }
    @Scheduled(fixedDelay = 60000)
    public void cleanup() { sessions.entrySet().removeIf(e -> !e.getValue().expiresAt.isAfter(clock.instant())); }
}
