import React, { useEffect, useState, useRef, type FormEvent, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import {
  CalendarDays, House, ListTodo, Plus, ChevronRight, ChevronLeft, MapPin,
  Check, X, Pencil, Trash2, Sun, BookOpen, GraduationCap, Copy, Bell, CircleAlert, RefreshCw,
} from 'lucide-react';
import { api, type Lesson, type LessonInput, type Task, type TaskInput } from './api';
import { today, shiftDate, formatDate, capital, shortTime, countLabel } from './dates';
import './styles.css';

type View = 'home' | 'schedule' | 'tasks';
type Modal = {kind:'lesson', item?:Lesson} | {kind:'task', item?:Task} | {kind:'digest'} | null;
const tabs = [
  {id:'home' as View, name:'Сьогодні', Icon:House},
  {id:'schedule' as View, name:'Розклад', Icon:CalendarDays},
  {id:'tasks' as View, name:'Завдання', Icon:ListTodo},
];

function App() {
  const [view, setView] = useState<View>('home');
  const [selected, setSelected] = useState(today);
  const [lessons, setLessons] = useState<Lesson[]>([]);
  const [tasks, setTasks] = useState<Task[]>([]);
  const [modal, setModal] = useState<Modal>(null);
  const [filter, setFilter] = useState<'all'|'active'|'done'>('active');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [digestText, setDigestText] = useState('');
  const [digestLoading, setDigestLoading] = useState(false);

  const now = today();
  async function refresh() {
    setLoading(true); setError('');
    try {
      const [newLessons,newTasks] = await Promise.all([api.lessons(), api.tasks()]);
      setLessons(newLessons); setTasks(newTasks);
    } catch (e) { setError('Не вдалося під’єднатися до сервера. Перевір, чи запущений backend, і спробуй ще раз.'); }
    finally { setLoading(false); }
  }
  useEffect(() => { void refresh(); }, []);
  useEffect(() => { if (!notice) return; const timeout = setTimeout(() => setNotice(''), 3000); return () => clearTimeout(timeout); }, [notice]);

  const selectedLessons = lessons.filter(l => l.date === selected).sort((a,b) => a.startTime.localeCompare(b.startTime));
  const todayLessons = lessons.filter(l => l.date === now);
  const due = tasks.filter(t => !t.completed && t.dueDate <= now);
  const activeTasks = tasks.filter(t => !t.completed);
  const visibleTasks = tasks.filter(t => filter==='all' || (filter==='done' ? t.completed : !t.completed));
  const completed = tasks.filter(t => t.completed).length;
  const nextLesson = todayLessons.find(l => l.endTime.slice(0,5) > new Intl.DateTimeFormat('en-GB', {timeZone:'Europe/Kyiv', hour:'2-digit', minute:'2-digit', hourCycle:'h23'}).format(new Date()));
  function navigate(v: View) {
    setView(v);
    if(v==='home') setSelected(now);
    window.scrollTo({top:0,behavior:'instant'});
  }
  async function change(action: () => Promise<unknown>, message: string) {
    setBusy(true); setError('');
    try {
      await action();
      setModal(null);
      setNotice(message);
      await refresh();
    } catch(e) { setError(e instanceof Error ? e.message : 'Не вдалося зберегти зміни'); }
    finally { setBusy(false); }
  }
  async function openDigest() {
    setModal({kind:'digest'}); setDigestText(''); setDigestLoading(true); setError('');
    try { setDigestText((await api.digest(view==='home' ? now : selected)).text); }
    catch { setError('Не вдалося сформувати дайджест.'); }
    finally { setDigestLoading(false); }
  }

  const lessonList = (items: Lesson[]) => items.length ? (
    <div className="timeline">
      {items.map((lesson, i) => (
        <article className="lesson-row" key={lesson.id}>
          <div className="lesson-time"><b>{shortTime(lesson.startTime)}</b><span>{shortTime(lesson.endTime)}</span></div>
          <div className={'lesson-dot color-'+i%4}></div>
          <div className="lesson-card">
            <div className="lesson-content"><h3>{lesson.subject}</h3>
              {lesson.teacher && <p>{lesson.teacher}</p>}
              {lesson.classRoom && <span className="detail"><MapPin size={13}/>{lesson.classRoom}</span>}
            </div>
            <button className="icon subtle" aria-label={'Редагувати '+lesson.subject} onClick={()=>{setError(''); setModal({kind:'lesson',item:lesson});}}><Pencil size={17}/></button>
          </div>
        </article>
      ))}
    </div>
  ) : <Empty Icon={CalendarDays} title="На цей день пар немає" text="Можна відпочити або додати заняття." action={()=>setModal({kind:'lesson'})} label="Додати пару"/>;

  const taskList = (items: Task[]) => items.length ? <div className="task-list">
    {items.map(task => (
      <article className={'task-row'+(task.completed?' completed':'')} key={task.id}>
        <button disabled={busy} className={'task-check'+(task.completed?' checked':'')} aria-label={task.completed?'Позначити невиконаним':'Позначити виконаним'} aria-pressed={task.completed} onClick={()=>void change(()=>api.saveTask({...task,completed:!task.completed},task.id), task.completed?'Повернуто до завдань':'Завдання виконано')} >{task.completed && <Check size={15}/>}</button>
        <button className="task-main" onClick={()=>{setError('');setModal({kind:'task',item:task});}}>
          <h3>{task.title}</h3><p>{[task.subject,formatDate(task.dueDate,{day:'numeric',month:'short'})].filter(Boolean).join(' · ')}</p>
        </button>
        {!task.completed && task.dueDate < now ? <span className="tag urgent">Прострочено</span> : !task.completed && task.priority==='high' && <span className="tag high">Важливо</span>}
        <button className="icon subtle" aria-label={'Редагувати '+task.title} onClick={()=>{setError('');setModal({kind:'task',item:task});}}><ChevronRight size={17}/></button>
      </article>
    ))}
  </div> : <Empty Icon={ListTodo} title={filter==='done' && view==='tasks'?'Виконаних завдань ще немає':'Тут поки порожньо'} text={filter==='done' && view==='tasks'?'Познач завдання виконаним, і воно з’явиться тут.':'Додай завдання, щоб нічого не забути.'} action={filter==='done' && view==='tasks'?undefined:()=>setModal({kind:'task'})} label="Додати завдання"/>;

  return <div className="shell">
    <aside className="sidebar">
      <div className="brand"><div className="brand-icon"><GraduationCap size={24}/></div><div><strong>campus<span>.</span></strong><small>COMPANION</small></div></div>
      <nav aria-label="Основна навігація">{tabs.map(({id,name,Icon})=><button key={id} onClick={()=>navigate(id)} className={'nav-link '+(view===id?'active':'')} aria-current={view===id?'page':undefined}><Icon size={21}/><span>{name}</span>{id==='tasks'&&activeTasks.length>0&&<span className="nav-count">{activeTasks.length}</span>}</button>)}</nav>
      <div className="sidebar-bottom"><span className="status-dot"></span>Локальний режим</div>
    </aside>
    <main className="main">
      <header className="mobile-brand"><div className="brand"><div className="brand-icon"><GraduationCap size={21}/></div><strong>campus<span>.</span></strong></div><span className="local-pill"><span className="status-dot"></span>Локально</span></header>
      <div className="page-header">
        <div><p className="overline">{view==='home'?capital(formatDate(now,{weekday:'long',day:'numeric',month:'long'})):view==='schedule'?'Навчальний календар':'Навчальний планер'}</p>
        <h1>{view==='home'?'Твій день':view==='schedule'?'Розклад':'Завдання'}</h1></div>
        <button className="primary" onClick={()=>{setError('');setModal(view==='tasks'?{kind:'task'}:{kind:'lesson'});}}><Plus size={20}/><span>{view==='tasks'?'Завдання':'Пара'}</span></button>
      </div>
      {error && !modal && <div className="error-banner" role="alert"><CircleAlert size={20}/><span>{error}</span><button onClick={()=>void refresh()}><RefreshCw size={16}/>Повторити</button></div>}
      {loading ? <div className="loading" aria-live="polite"><div className="spinner"/>Завантажуємо твій план…</div> : <>
        {view==='home' && <>
          <section className="day-card">
            <div className="day-copy"><div className="sun"><Sun size={20}/> План на сьогодні</div>
              <h2>{todayLessons.length?countLabel(todayLessons.length,['пара','пари','пар']):'Вільний день'}</h2>
              <p>{nextLesson ? 'Найближча: '+nextLesson.subject+' · '+shortTime(nextLesson.startTime) : todayLessons.length?'Усі заняття на сьогодні завершено.':'Сьогодні немає занять у розкладі.'}</p>
              <button className="digest-button" onClick={()=>void openDigest()}><Bell size={16}/> Дайджест дня <ChevronRight size={16}/></button>
            </div>
            <div className="day-summary"><div className="day-ring"><strong>{String(activeTasks.length).padStart(2,'0')}</strong><span>активних</span></div><span>{due.length} до сьогодні</span></div>
          </section>
          <div className="section-title"><h2>Заняття сьогодні</h2><button className="text-action" onClick={()=>navigate('schedule')}>Розклад <ChevronRight size={17}/></button></div>
          {lessonList(todayLessons)}
          <div className="section-title"><h2>Найближчі завдання</h2><button className="text-action" onClick={()=>navigate('tasks')}>Усі <ChevronRight size={17}/></button></div>
          {taskList(activeTasks.slice(0,3))}
        </>}
        {view==='schedule' && <>
          <section className="calendar-panel">
            <div className="calendar-heading"><div><h2>{capital(formatDate(selected,{month:'long',year:'numeric'}))}</h2><p>{selected===now?'Сьогодні':capital(formatDate(selected,{weekday:'long',day:'numeric',month:'long'}))}</p></div><div className="calendar-arrows"><button className="icon" aria-label="Попередній тиждень" onClick={()=>setSelected(shiftDate(selected,-7))}><ChevronLeft size={20}/></button><button className="icon" aria-label="Наступний тиждень" onClick={()=>setSelected(shiftDate(selected,7))}><ChevronRight size={20}/></button></div></div>
            <div className="date-strip">{Array.from({length:7},(_,i)=>shiftDate(selected,i-3)).map(date=><button key={date} className={'date-tile '+(date===selected?'selected':'')} aria-pressed={date===selected} onClick={()=>setSelected(date)}><span>{formatDate(date,{weekday:'short'}).replace('.','')}</span><b>{date.slice(-2)}</b><i className={lessons.some(l=>l.date===date)?'has-lessons':''}/></button>)}</div>
            <div className="calendar-footer"><label className="date-picker"><CalendarDays size={16}/><input aria-label="Обрати дату" type="date" value={selected} onChange={e=>e.target.value&&setSelected(e.target.value)}/></label><button className="text-action" onClick={()=>setSelected(now)}>Сьогодні</button></div>
          </section>
          <div className="section-title"><h2>{countLabel(selectedLessons.length,['заняття','заняття','занять'])}</h2><button className="text-action" onClick={()=>void openDigest()}><Bell size={16}/> Дайджест</button></div>
          {lessonList(selectedLessons)}
        </>}
        {view==='tasks' && <>
          <section className="progress-card"><div><p className="overline">Твій прогрес</p><h2>{completed} / {tasks.length} виконано</h2></div><span className="progress-percent">{tasks.length?Math.round(completed/tasks.length*100):0}%</span><div className="progress-track"><div style={{width:(tasks.length?completed/tasks.length*100:0)+'%'}}/></div></section>
          <div className="filter-bar">{([['active','Активні'],['done','Виконані'],['all','Усі']] as const).map(([id,label])=><button className={filter===id?'selected':''} key={id} onClick={()=>setFilter(id)}>{label}</button>)}</div>
          {taskList(visibleTasks)}
        </>}
      </>}
    </main>
    <nav className="bottom-nav" aria-label="Мобільна навігація">{tabs.map(({id,name,Icon})=><button key={id} onClick={()=>navigate(id)} className={view===id?'active':''} aria-current={view===id?'page':undefined}><div className="nav-icon"><Icon size={23}/></div><span>{name}</span></button>)}</nav>
    {notice && <div className="toast" role="status"><Check size={18}/>{notice}</div>}
    {modal && <Dialog title={modal.kind==='lesson'?(modal.item?'Редагувати пару':'Нова пара'):modal.kind==='task'?(modal.item?'Редагувати завдання':'Нове завдання'):'Дайджест дня'} close={()=>{if(!busy){setModal(null);setError('');}}}>
      {error && <div className="form-error" role="alert">{error}</div>}
      {modal.kind==='lesson' && <LessonForm key={modal.item?.id??'new'} item={modal.item} date={view==='home'?now:selected} busy={busy} onSave={input=>void change(()=>api.saveLesson(input,modal.item?.id),'Розклад оновлено')} onDelete={modal.item?()=>void change(()=>api.deleteLesson(modal.item!.id),'Заняття видалено'):undefined}/>}
      {modal.kind==='task' && <TaskForm key={modal.item?.id??'new'} item={modal.item} date={now} busy={busy} onSave={input=>void change(()=>api.saveTask(input,modal.item?.id),'Завдання збережено')} onDelete={modal.item?()=>void change(()=>api.deleteTask(modal.item!.id),'Завдання видалено'):undefined}/>}
      {modal.kind==='digest' && <>{digestLoading?<div className="loading"><div className="spinner"/>Формуємо план…</div>:digestText&&<div className="digest-preview">{digestText}</div>}<p className="helper">Попередній вигляд повідомлення. Надсилання до Telegram ще не підключено.</p><button className="primary full" disabled={!digestText} onClick={async()=>{try{await navigator.clipboard.writeText(digestText);setNotice('Скопійовано');}catch{setError('Не вдалося скопіювати. Виділи текст вручну.');}}}><Copy size={17}/>Скопіювати</button></>}
    </Dialog>}
  </div>;
}

function Empty({Icon,title,text,action,label}: {Icon:typeof BookOpen,title:string,text:string,action?:()=>void,label:string}) {
  return <div className="empty"><div><Icon size={26}/></div><h3>{title}</h3><p>{text}</p>{action&&<button className="text-action" onClick={action}><Plus size={16}/>{label}</button>}</div>;
}
function Dialog({title,close,children}:{title:string,close:()=>void,children:ReactNode}) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(()=>{const el=ref.current;el?.showModal();return ()=>el?.close();},[]);
  return <dialog ref={ref} className="dialog" onCancel={e=>{e.preventDefault();close();}} onClick={e=>{if(e.target===ref.current)close();}}>
    <div className="dialog-inner"><div className="dialog-title"><h2>{title}</h2><button className="icon" onClick={close} aria-label="Закрити"><X size={21}/></button></div>{children}</div>
  </dialog>;
}
type FormProps<T,I> = {item?:T,date:string,busy:boolean,onSave:(input:I)=>void,onDelete?:()=>void};
function LessonForm({item,date,busy,onSave,onDelete}:FormProps<Lesson,LessonInput>) {
  const [form,setForm]=useState<LessonInput>(item?{...item,startTime:shortTime(item.startTime),endTime:shortTime(item.endTime)}:{subject:'',teacher:'',classRoom:'',date,startTime:'08:30',endTime:'09:15'});
  const edit=(key:keyof LessonInput,value:string)=>setForm(prev=>({...prev,[key]:value}));
  const [confirm,setConfirm]=useState(false);
  return <form onSubmit={(e:FormEvent)=>{e.preventDefault();onSave(form);}}>
    <label>Назва предмета<input required autoFocus placeholder="Наприклад, Java" value={form.subject} onChange={e=>edit('subject',e.target.value)}/></label>
    <label>Викладач<input placeholder="Ім’я викладача" value={form.teacher} onChange={e=>edit('teacher',e.target.value)}/></label>
    <label>Аудиторія<input placeholder="Кабінет або онлайн" value={form.classRoom} onChange={e=>edit('classRoom',e.target.value)}/></label>
    <label>Дата<input required type="date" value={form.date} onChange={e=>edit('date',e.target.value)}/></label>
    <div className="form-row"><label>Початок<input required type="time" value={form.startTime} onChange={e=>edit('startTime',e.target.value)}/></label><label>Кінець<input required type="time" value={form.endTime} onChange={e=>edit('endTime',e.target.value)}/></label></div>
    <button className="primary full" disabled={busy}>{busy?'Збереження…':'Зберегти пару'}</button>
    {onDelete&&<DeleteAction confirm={confirm} setConfirm={setConfirm} onDelete={onDelete} busy={busy}/>}
  </form>
}
function TaskForm({item,date,busy,onSave,onDelete}:FormProps<Task,TaskInput>) {
  const [form,setForm]=useState<TaskInput>(item||{title:'',subject:'',dueDate:date,completed:false,priority:'normal'});
  const [confirm,setConfirm]=useState(false);
  return <form onSubmit={(e:FormEvent)=>{e.preventDefault();onSave(form);}}>
    <label>Завдання<input required autoFocus placeholder="Наприклад, лабораторна №3" value={form.title} onChange={e=>setForm(p=>({...p,title:e.target.value}))}/></label>
    <label>Предмет<input placeholder="Назва предмета" value={form.subject} onChange={e=>setForm(p=>({...p,subject:e.target.value}))}/></label>
    <label>Дедлайн<input type="date" required value={form.dueDate} onChange={e=>setForm(p=>({...p,dueDate:e.target.value}))}/></label>
    <label>Пріоритет<select value={form.priority} onChange={e=>setForm(p=>({...p,priority:e.target.value as TaskInput['priority']}))}><option value="normal">Звичайний</option><option value="high">Важливий</option></select></label>
    <button className="primary full" disabled={busy}>{busy?'Збереження…':'Зберегти завдання'}</button>
    {onDelete&&<DeleteAction confirm={confirm} setConfirm={setConfirm} onDelete={onDelete} busy={busy}/>}
  </form>
}
function DeleteAction({confirm,setConfirm,onDelete,busy}:{confirm:boolean,setConfirm:(v:boolean)=>void,onDelete:()=>void,busy:boolean}) {
  return <div className="delete-actions">{confirm?<><button type="button" className="secondary" onClick={()=>setConfirm(false)}>Скасувати</button><button type="button" className="danger" disabled={busy} onClick={onDelete}>Так, видалити</button></>:<button type="button" className="delete-link" onClick={()=>setConfirm(true)}><Trash2 size={16}/>Видалити</button>}</div>;
}
createRoot(document.getElementById('root')!).render(<App/>);
