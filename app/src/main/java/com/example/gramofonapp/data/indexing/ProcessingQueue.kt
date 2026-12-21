package com.example.gramofonapp.data.indexing

/**
 * Потокобезопасная FIFO-очередь задач фонового пайплайна.
 * Намеренно без бюджетов/курсоров: политика планирования — снаружи (lane/драйвер).
 */
class ProcessingQueue<T> {
    private val deque = ArrayDeque<T>()

    @Synchronized fun enqueue(tasks: Collection<T>) { deque.addAll(tasks) }
    @Synchronized fun poll(): T? = deque.removeFirstOrNull()
    @get:Synchronized
    val pending: Int get() = deque.size
}