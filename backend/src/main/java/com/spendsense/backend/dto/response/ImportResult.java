package com.spendsense.backend.dto.response;
import java.util.UUID;
public record ImportResult(UUID importId,String status,int inserted,int skipped,int rejected,int reviewRequired) {}
