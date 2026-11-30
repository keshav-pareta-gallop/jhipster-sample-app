package io.github.jhipster.sample.web.rest;

import io.github.jhipster.sample.service.TransferService;
import io.github.jhipster.sample.service.dto.TransferRequest;
import io.github.jhipster.sample.service.dto.TransferResult;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tech.jhipster.web.util.HeaderUtil;

/**
 * REST controller for transfers between two accounts of the same owner.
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
     * {@code POST  /transfers} : Transfer money between two of the caller's accounts.
     *
     * @param request the transfer to make.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and the paired debit/credit with both new balances,
     * or status {@code 400 (Bad Request)} ({@code sameaccount}, {@code insufficientfunds}, invalid amount),
     * or status {@code 404 (Not Found)} ({@code accountnotfound}) if an account is missing or not the caller's.
     */
    @PostMapping("")
    public ResponseEntity<TransferResult> createTransfer(@Valid @RequestBody TransferRequest request) {
        LOG.debug("REST request to transfer : {}", request);
        TransferResult result = transferService.transfer(request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.transferRef()))
            .body(result);
    }
}
