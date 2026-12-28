export type Lesson = {
  id: number; subject: string; teacher: string; classRoom: string;
  date: string; startTime: string; endTime: string;
};
export type Task = {
  id: number; title: string; subject: string; dueDate: string;
  completed: boolean; priority: 'normal' | 'high';
};
export type LessonInput = Omit<Lesson, 'id'>;
export type TaskInput = Omit<Task, 'id'>;

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch('/api' + path, {
    ...init,
    headers: { ...(init?.body ? { 'Content-Type': 'application/json' } : {}), ...init?.headers }
  });
  if (!response.ok) {
    let message = 'Помилка сервера (' + response.status + ')';
    try {
      const error = await response.json();
      message = error.message || error.detail || message;
    } catch { /* fallback */ }
    throw new Error(message);
  }
  return response.status === 204 ? undefined as T : response.json();
}
const save = <T, I>(path: string, input: I, id?: number) =>
  request<T>(path + (id == null ? '' : '/' + id), {
    method: id == null ? 'POST' : 'PUT', body: JSON.stringify(input)
  });

export const api = {
  lessons: () => request<Lesson[]>('/lessons'),
  tasks: () => request<Task[]>('/tasks'),
  saveLesson: (input: LessonInput, id?: number) => save<Lesson, LessonInput>('/lessons', input, id),
  deleteLesson: (id: number) => request<void>('/lessons/' + id, { method: 'DELETE' }),
  saveTask: (input: TaskInput, id?: number) => save<Task, TaskInput>('/tasks', input, id),
  deleteTask: (id: number) => request<void>('/tasks/' + id, { method: 'DELETE' }),
  digest: (date: string) => request<{text:string}>('/digest?date=' + encodeURIComponent(date)),
};
