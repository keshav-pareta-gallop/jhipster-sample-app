package io.github.jhipster.sample.web.rest;

import io.github.jhipster.sample.service.TransferService;
import io.github.jhipster.sample.service.dto.TransferRequestDTO;
import io.github.jhipster.sample.service.dto.TransferResultDTO;
import jakarta.validation.Valid;
import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.jhipster.web.util.HeaderUtil;

/**
 * REST controller for transfers between two accounts of the same user.
 */
@RestController
@RequestMapping("/api/transfers")
public class TransferResource {

    private static final Logger LOG = LoggerFactory.getLogger(TransferResource.class);

    private static final String ENTITY_NAME = "transfer";

    @Value("${jhipster.clientApp.name:jhipsterSampleApplication}")
    private String applicationName;

    private final TransferService transferService;

    public TransferResource(TransferService transferService) {
        this.transferService = transferService;
    }

    /**
     * {@code POST  /transfers} : move money from one account to another as a paired debit and credit.
     *
     * @return {@code 201 (Created)} with the {@link TransferResultDTO}; {@code 400} invalid amount / same account /
     * different owners; {@code 404} account not accessible; {@code 422} insufficient funds (nothing persisted).
     */
    @PostMapping("")
    public ResponseEntity<TransferResultDTO> createTransfer(@Valid @RequestBody TransferRequestDTO request) {
        LOG.debug("REST request to transfer : {}", request);
        TransferResultDTO result = transferService.transfer(request);
        return ResponseEntity.created(URI.create("/api/transfers/" + result.transferRef()))
            .headers(HeaderUtil.createAlert(applicationName, applicationName + "." + ENTITY_NAME + ".created", result.transferRef()))
            .body(result);
    }
}
