package elm.api.client;

import elm.api.dto.AddressSnapshotDTO;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "elm-account-service")
public interface AccountClient {

    @GetMapping("/internal/account/addresses/{id}")
    AddressSnapshotDTO address(@PathVariable("id") Long id);
}
