package com.feanor114.configstore.storage.jpa;

import com.feanor114.configstore.model.ConfigEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ConfigEntryRepository extends JpaRepository<ConfigEntry, String> {}
