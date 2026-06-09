package com.syncly.synclyapisource.shipment.provider.ghn.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class GhnGenTokenData {

    @JsonProperty("token")
    private String token;
}
