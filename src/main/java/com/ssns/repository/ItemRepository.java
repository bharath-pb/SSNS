package com.ssns.repository;

import com.ssns.domain.Item;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ItemRepository extends JpaRepository<Item, Long> {

    Optional<Item> findByItemCode(String itemCode);

    List<Item> findByItemCodeIn(Collection<String> itemCodes);
}
