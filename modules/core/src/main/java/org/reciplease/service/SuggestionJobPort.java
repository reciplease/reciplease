package org.reciplease.service;

import java.util.List;

public interface SuggestionJobPort {

    boolean submit(String pendingId, byte[] expirationImage, byte[] measureImage, String productHint);

    boolean submitBarcode(String pendingId, byte[] barcodeImage);

    boolean submitProduct(String pendingId, List<byte[]> packImages, String productHint);
}
