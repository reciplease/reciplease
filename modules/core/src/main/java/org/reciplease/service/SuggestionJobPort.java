package org.reciplease.service;

public interface SuggestionJobPort {

    boolean submit(String pendingId, byte[] expirationImage, byte[] measureImage, String productHint);
}
