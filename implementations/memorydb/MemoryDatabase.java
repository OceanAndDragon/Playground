package implementations.memorydb;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

public class MemoryDatabase {

    // custom class to store value
    private static class Record {
        String value;
        long createdAt;
        long expireAt;

        public Record(String value) {
            this(value, -1, -1);
        }

        public Record(String value, long createdAt, long expireAt) {
            this.value = value;
            this.createdAt = createdAt;
            this.expireAt = expireAt;
        }
    }

    private Map<String, TreeMap<String, Record>> database;
    private TreeMap<Long, Map<String, TreeMap<String, Record>>> states;

    public MemoryDatabase() {
        // current database state
        this.database = new HashMap<>();
        // any backup states
        this.states = new TreeMap<>();
    }
    
    public void set(String key, String field, String value) {
        // create new record
        Record record = new Record(value);
        // put into current database state
        this.database.computeIfAbsent(key, v -> new TreeMap<>()).put(field, record);
    }

    public void setAt(String key, String field, String value, long timestamp, long ttlMs) {
        // if ttlMs is -1, no expiration
        // expire at should be added from give timestamp
        long expireAt = ttlMs == -1 ? -1 : timestamp + ttlMs;
        this.database.computeIfAbsent(key, v -> new TreeMap<>()).put(field, new Record(value, timestamp, expireAt));
    }

    public String get(String key, String field) {
        // check if key is present
        if (!this.database.containsKey(key)) return null;
        // get record by key and field
        Record record = this.database.get(key).get(field);
        // if record is not present
        if (record == null) return null;
        // if record is expired, delete
        if (this.isExpired(record)) {
            this.delete(key, field);
            return null;
        }
        return record.value;
    }

    public String getAt(String key, String field, long timestamp) {
        if (!this.database.containsKey(key)) return null;
        Record record = this.database.get(key).get(field);
        if (record == null) return null;
        // check if record is valid on given timestamp
        if (!this.isValidAt(record, timestamp)) {
            return null;
        }
        return record.value;
    }

    public boolean delete(String key, String field) {
        if (!this.database.containsKey(key)) return false;
        return this.database.get(key).remove(field) != null;
    }

    public int backup(long timestamp) {
        Map<String, TreeMap<String, Record>> backupState = new HashMap<>();
        this.deepcopy(this.database, backupState);
        this.states.put(timestamp, backupState);
        return this.getTotalCounts();
    }

    public int restore(long timestamp) {
        if (!this.states.containsKey(timestamp)) return 0;
        this.database.clear();
        this.deepcopy(this.states.get(timestamp), this.database);
        return this.getTotalCounts();
    }

    private boolean isExpired(Record record) {
        long now = System.currentTimeMillis();
        return record.expireAt != -1 && record.expireAt < now;
    }

    private boolean isValidAt(Record record, long timestamp) {
        // if created at is set and is in future compare to given timestamp, that means this record is not created at given timestamp, not valid
        if (record.createdAt != -1 && timestamp < record.createdAt) return false;
        // if expired at is set and is already expired at given timestamp, not valid
        if (record.expireAt != -1 && record.expireAt <= timestamp) return false;
        return true;
    }

    // public List<String[]> scan(String key) {
    //     TreeMap<String, Record> fields = database.getOrDefault(key, new TreeMap<>());
    //     return getAllFields(fields);
    // }

    public String scan(String key) {
        TreeMap<String, Record> fields = database.getOrDefault(key, new TreeMap<>());
        return getAllFields(fields);
    }

    // public List<String[]> scanPrefix(String key, String prefix) {
    //     SortedMap<String, Record> fields = database.getOrDefault(key, new TreeMap<>()).subMap(prefix, prefix + Character.MAX_VALUE);
    //     return getAllFields(fields);
    // }

    public String scanPrefix(String key, String prefix) {
        SortedMap<String, Record> fields = database.getOrDefault(key, new TreeMap<>()).subMap(prefix, prefix + Character.MAX_VALUE);
        return getAllFields(fields);
    }

    // private List<String[]> getAllFields(Map<String, Record> fields) {
    //     List<String[]> scannedFields = new ArrayList<>();
    //     for (Map.Entry<String, Record> entry : fields.entrySet()) {
    //         scannedFields.add(new String[] {entry.getKey(), entry.getValue().value});
    //     }
    //     return scannedFields;
    // }

    private String getAllFields(Map<String, Record> fields) {
        StringBuilder scannedFields = new StringBuilder();
        for (Map.Entry<String, Record> entry : fields.entrySet()) {
            if (scannedFields.length() > 0) {
                scannedFields.append(", ");
            }
            scannedFields.append(entry.getKey()).append("(").append(entry.getValue().value).append(")");
        }
        return scannedFields.toString();
    }

    private void deepcopy(Map<String, TreeMap<String, Record>> originalState, Map<String, TreeMap<String, Record>> newState) {
        for (Map.Entry<String, TreeMap<String, Record>> entry : originalState.entrySet()) {
            // should deep copy
            // the Record will be shallow copied to the field
            // but it is ok since we always create new Record for set
            newState.put(entry.getKey(), new TreeMap<>(entry.getValue()));
        }
    }

    private int getTotalCounts() {
        int counts = 0;
        for (Map.Entry<String, TreeMap<String, Record>> entry : this.database.entrySet()) {
            counts += entry.getValue().size();
        }
        return counts;
    }

}
