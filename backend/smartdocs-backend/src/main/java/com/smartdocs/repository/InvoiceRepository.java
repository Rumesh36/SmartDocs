package com.smartdocs.repository;

import com.smartdocs.entity.Invoice;
import com.smartdocs.entity.InvoiceReviewStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    List<Invoice> findAllByOrderByCreatedAtDesc();

    List<Invoice> findByReviewStatusOrderByCreatedAtDesc(InvoiceReviewStatus reviewStatus);

    List<Invoice> findByNormalizedVendorNameAndNormalizedInvoiceNumber(
            String normalizedVendorName,
            String normalizedInvoiceNumber
    );

    List<Invoice> findByNormalizedVendorNameAndNormalizedInvoiceNumberAndIdNot(
            String normalizedVendorName,
            String normalizedInvoiceNumber,
            UUID excludedId
    );
}
