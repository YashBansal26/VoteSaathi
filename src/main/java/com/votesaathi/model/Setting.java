package com.votesaathi.model;

import jakarta.persistence.*;

/** Simple key/value setting, used for the poll status and counters. */
@Entity
public class Setting {
    @Id
    private String name;
    private String val;

    protected Setting() {}

    public Setting(String name, String val) { this.name = name; this.val = val; }

    public String getName() { return name; }
    public String getVal() { return val; }
    public void setVal(String val) { this.val = val; }
}
