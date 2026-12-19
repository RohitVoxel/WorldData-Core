package net.wdc.core.api.network;

import net.wdc.core.world.voxel.PosPack;

import java.util.Arrays;

public final class PipeNetwork {

    public int nodeCount;
    public int endpoints;
    public int junctions;
    public int terminalCount;
    public int minX;
    public int minY;
    public int minZ;
    public int maxX;
    public int maxY;
    public int maxZ;
    public boolean capped;
    public boolean touchedUnloaded;
    public boolean startRejected;

    private long[] nodes = new long[0];
    private byte[] degrees = new byte[0];
    private long[] terminals = new long[0];

    public void reset() {
        nodeCount = 0;
        endpoints = 0;
        junctions = 0;
        terminalCount = 0;
        minX = Integer.MAX_VALUE;
        minY = Integer.MAX_VALUE;
        minZ = Integer.MAX_VALUE;
        maxX = Integer.MIN_VALUE;
        maxY = Integer.MIN_VALUE;
        maxZ = Integer.MIN_VALUE;
        capped = false;
        touchedUnloaded = false;
        startRejected = false;
    }

    public void load(long[] nodePositions, byte[] nodeDegrees, int count, long[] terminalPositions, int terminalCount) {
        this.nodes = Arrays.copyOf(nodePositions, count);
        this.degrees = Arrays.copyOf(nodeDegrees, count);
        this.terminals = Arrays.copyOf(terminalPositions, terminalCount);
        this.nodeCount = count;
        this.terminalCount = terminalCount;
    }

    public long nodeAt(int index) {
        if (index < 0 || index >= nodeCount) throw new IndexOutOfBoundsException("index " + index + " of " + nodeCount);
        return nodes[index];
    }

    public int x(int index) {
        return PosPack.x(nodeAt(index));
    }

    public int y(int index) {
        return PosPack.y(nodeAt(index));
    }

    public int z(int index) {
        return PosPack.z(nodeAt(index));
    }

    public int degree(int index) {
        if (index < 0 || index >= nodeCount) throw new IndexOutOfBoundsException("index " + index + " of " + nodeCount);
        return degrees[index];
    }

    public long terminalAt(int index) {
        if (index < 0 || index >= terminalCount) throw new IndexOutOfBoundsException("index " + index + " of " + terminalCount);
        return terminals[index];
    }
}
