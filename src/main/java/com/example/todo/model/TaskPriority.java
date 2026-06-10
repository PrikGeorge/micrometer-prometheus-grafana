package com.example.todo.model;

/**
 * Приоритеты задачи в TODO-приложении.
 * 
 * Используется для определения важности задачи
 * и в качестве тега для метрик распределения.
 */
public enum TaskPriority {
    /** Низкий приоритет - можно отложить */
    LOW(1),
    
    /** Средний приоритет - стандартные задачи */
    MEDIUM(2),
    
    /** Высокий приоритет - требует внимания */
    HIGH(3),
    
    /** Критический приоритет - срочно */
    CRITICAL(4);

    private final int weight;

    TaskPriority(int weight) {
        this.weight = weight;
    }

    /**
     * Возвращает числовой вес приоритета для метрик Distribution Summary.
     * @return числовой вес от 1 до 4
     */
    public int getWeight() {
        return weight;
    }
}
