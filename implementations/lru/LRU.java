package implementation.lru;

import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;

public class LRU {

    private static class Node {
        int key;
        int value;
        Node prev;
        Node next;
        long expireAt;

        public Node(int key, int value, long expireAt) {
            this.key = key;
            this.value = value;
            this.expireAt = expireAt;
        }
    }

    private Node head;
    private Node tail;
    private Map<Integer, Node> nodeMap;
    private PriorityQueue<Node> nodeQueue;
    private int capacity;
    private long defaultTtlMs;
    private final Object lock;

    private static final int LRU_DEFAULT_CAPACITY = 10;
    private static final long LRU_DEFAULT_TTL_MS = 10000L;

    public LRU() {
        this(LRU_DEFAULT_CAPACITY, LRU_DEFAULT_TTL_MS);
    }

    public LRU(int capacity, long defaultTtlMs) {
        this.head = new Node(-1, -1, -1);
        this.tail = new Node(-1, -1, -1);
        this.nodeMap = new HashMap<>();
        this.nodeQueue = new PriorityQueue<>((a, b) -> Long.compare(a.expireAt, b.expireAt));
        this.lock = new Object();
        this.capacity = capacity;
        this.defaultTtlMs = defaultTtlMs;
    }

    public int get(int key) {
        // get lock before update cache
        synchronized (this.lock) {
            // if key is not in cache
            if (!this.nodeMap.containsKey(key)) {
                return -1;
            }
            // get node
            Node node = this.nodeMap.get(key);
            // if expired
            if (this.isNodeExpired(node)) {
                this.remove(node);
                return -1;
            }
            // move to front
            this.moveToFront(node);
            // return value
            return node.value;
        }
    }

    public void put(int key, int value) {
        this.put(key, value, this.defaultTtlMs);
    }

    public void put(int key, int value, long ttlMs) {
        // get current time
        long expireAt = System.currentTimeMillis() + ttlMs;
        // get lock before update
        synchronized (this.lock) {
            // if key is in cache
            if (this.nodeMap.containsKey(key)) {
                // get node
                Node node = this.nodeMap.get(key);
                // update value
                node.value = value;
                // update expire at
                node.expireAt = expireAt;
                // move to front
                this.moveToFront(node);
                // remove from node queue and insert again for re-score
                this.nodeQueue.remove(node);
                this.nodeQueue.offer(node);
            } else {
                // create new node
                Node node = new Node(key, value, expireAt);
                // add to front
                this.addToFront(node);
                // add to node map
                this.nodeMap.put(key, node);
                // add to node queue
                this.nodeQueue.offer(node);
                // if exceeds capacity, pop from tail
                if (this.capacity < this.nodeMap.size()) {
                    this.remove(this.tail.prev);
                }
            }
        }
    }

    public void delete(int key) {
        // get lock before update
        synchronized (this.lock) {
            // get node by key
            Node node = this.nodeMap.get(key);
            if (node != null) {
                // remove node
                this.remove(node);
            }
        }
    }

    public void clear() {
        // get lock before update
        synchronized (this.lock) {
            // get start node
            Node curr = this.head.next;
            // iterate through nodes
            while (curr != null && curr != this.tail) {
                // store next pointer
                Node next = curr.next;
                // check if node is expired
                if (this.isNodeExpired(curr)) {
                    this.remove(curr);
                }
                curr = next;
            }
        }
    }

    public void clearFromQueue() {
        // get lock before update
        synchronized (this.lock) {
            while (!this.nodeQueue.isEmpty()) {
                // get node
                Node node = this.nodeQueue.peek();
                // check if node is expired
                if (this.isNodeExpired(node)) {
                    this.nodeQueue.poll();
                    // get prev and next
                    Node prev = node.prev, next = node.next;
                    prev.next = next;
                    next.prev = prev;
                    // remove from node map
                    this.nodeMap.remove(node.key);
                } else {
                    // we can stop here since node queue is sorted by expired at
                    break;
                }
            }
        }
    }

    private void remove(Node node) {
        // get prev and next
        Node prev = node.prev, next = node.next;
        prev.next = next;
        next.prev = prev;
        // remove from node map
        this.nodeMap.remove(node.key);
        // remove from node queue
        this.nodeQueue.remove(node);
    }

    private void addToFront(Node node) {
        // get prev and next
        Node prev = this.head, next = this.head.next;
        // update pointers
        prev.next = node;
        node.next = next;
        next.prev = node;
        node.prev = prev;
    }

    private void moveToFront(Node node) {
        // get current prev and next
        Node prev = node.prev, next = node.next;
        // update pointers
        prev.next = next;
        next.prev = prev;
        // get new prev and next
        prev = this.head;
        next = this.head.next;
        // update pointers
        prev.next = node;
        node.next = next;
        next.prev = node;
        node.prev = prev;
    }

    private boolean isNodeExpired(Node node) {
        long now = System.currentTimeMillis();
        return node.expireAt < now;
    }

}