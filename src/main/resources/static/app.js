'use strict';

const apiRoot = '/api/v1';
const byId = (id) => document.getElementById(id);
const login = byId('login');
const studentDetails = byId('student-details');
const userForm = byId('user-form');
let token;
let roles = [];
let studentId;
let editingUser;
let session = 0;

async function api(path, method = 'GET', body) {
    const headers = { Accept: 'application/json' };
    if (token) headers.Authorization = 'Bearer ' + token;
    if (body !== undefined) headers['Content-Type'] = 'application/json';

    const response = await fetch(apiRoot + path, {
        method, headers, body: JSON.stringify(body)
    });
    if (!response.ok) {
        const problem = await response.json().catch(() => ({}));
        const error = new Error(problem.message || problem.error || 'HTTP ' + response.status);
        error.status = response.status;
        throw error;
    }
    const content = await response.text();
    return content ? JSON.parse(content) : null;
}

async function run(action, isLogin = false) {
    const currentSession = session;
    byId('status').textContent = '';
    try {
        await action();
    } catch (error) {
        if (currentSession !== session) return;
        if (!isLogin && error.status === 401) logout();
        byId('status').textContent = isLogin && [401, 403].includes(error.status)
            ? 'Проверьте почту и пароль.'
            : error.message;
    }
}

function bindForm(form, action, isLogin = false) {
    form.addEventListener('submit', async (event) => {
        event.preventDefault();
        const button = event.submitter;
        if (button) button.disabled = true;
        try {
            await run(() => action(new FormData(form)), isLogin);
        } finally {
            if (button) button.disabled = false;
        }
    });
}

function logout() {
    session++;
    token = undefined;
    roles = [];
    studentId = undefined;
    login.reset();
    login.hidden = false;
    byId('account').hidden = true;
    byId('students').hidden = true;
    byId('users').hidden = true;
    byId('student-list').replaceChildren();
    byId('user-list').replaceChildren();
    studentDetails.hidden = true;
    byId('status').textContent = '';
    resetUserForm();
}

function button(text, action) {
    const result = document.createElement('button');
    result.type = 'button';
    result.textContent = text;
    result.addEventListener('click', () => run(action));
    return result;
}

async function loadStudents() {
    const currentSession = session;
    const { response } = await api('/student');
    if (currentSession !== session) return;

    byId('student-list').replaceChildren(...response.map((student) => {
        const item = document.createElement('li');
        item.append(button([student.name, student.surname].filter(Boolean).join(' ') || 'Студент #' + student.id,
            () => openStudent(student.id)));
        return item;
    }));
}

async function openStudent(id) {
    studentId = id;
    studentDetails.hidden = true;
    const currentSession = session;
    const student = await api('/student/' + id);
    if (currentSession !== session || studentId !== id) return;

    byId('student-name').textContent = [student.name, student.surname].filter(Boolean).join(' ') || 'Студент #' + id;
    studentDetails.elements.phoneNumber.value = student.phoneNumber ?? '';
    studentDetails.elements.email.value = student.email ?? '';
    studentDetails.hidden = false;
}

function resetUserForm() {
    editingUser = undefined;
    userForm.reset();
    userForm.elements.email.readOnly = false;
    userForm.elements.password.required = true;
    userForm.elements.password.closest('label').hidden = false;
    byId('cancel-user').hidden = true;
    byId('save-user').textContent = 'Добавить';
}

function editUser(user) {
    resetUserForm();
    editingUser = user;
    userForm.elements.email.value = user.email;
    userForm.elements.email.readOnly = true;
    userForm.elements.password.required = false;
    userForm.elements.password.closest('label').hidden = true;
    for (const role of userForm.querySelectorAll('[name="roles"]')) {
        role.checked = user.roles.includes(role.value);
    }
    byId('cancel-user').hidden = false;
    byId('save-user').textContent = 'Сохранить роли';
}

async function loadUsers() {
    const currentSession = session;
    const { responses } = await api('/users');
    if (currentSession !== session) return;

    byId('user-list').replaceChildren(...responses.map((user) => {
        const item = document.createElement('li');
        item.append(user.email + ' (' + user.roles.join(', ') + ') ',
            button('Роли', () => editUser(user)), ' ',
            button('Удалить', async () => {
                if (!window.confirm('Удалить пользователя ' + user.email + '?')) return;
                await api('/users/' + user.id, 'DELETE');
                if (editingUser?.id === user.id) resetUserForm();
                await loadUsers();
            }));
        return item;
    }));
}

bindForm(login, async (data) => {
    const result = await api('/auth/login', 'POST', Object.fromEntries(data));
    token = result.token;
    roles = result.roles;
    login.reset();
    login.hidden = true;
    byId('account').hidden = false;

    const admin = roles.includes('ROLE_ADMIN');
    const canReadStudents = admin || roles.includes('ROLE_TEACHER');
    const canManageUsers = roles.includes('ROLE_SUPER_ADMIN');
    byId('students').hidden = !canReadStudents;
    byId('add-student').hidden = !admin;
    byId('save-student').hidden = !admin;
    byId('delete-student').hidden = !admin;
    studentDetails.elements.phoneNumber.readOnly = !admin;
    studentDetails.elements.email.readOnly = !admin;
    byId('users').hidden = !canManageUsers;

    await Promise.all([
        canReadStudents ? loadStudents() : undefined,
        canManageUsers ? loadUsers() : undefined
    ]);
}, true);

byId('logout').addEventListener('click', logout);
byId('cancel-user').addEventListener('click', resetUserForm);

bindForm(byId('add-student'), async (data) => {
    await api('/student/save', 'POST', Object.fromEntries(data));
    byId('add-student').reset();
    await loadStudents();
});

bindForm(studentDetails, async (data) => {
    if (!roles.includes('ROLE_ADMIN') || studentId === undefined) return;
    await api('/student/' + studentId, 'PUT', Object.fromEntries(data));
    byId('status').textContent = 'Контакты сохранены.';
});

byId('delete-student').addEventListener('click', () => run(async () => {
    const id = studentId;
    if (id === undefined || !window.confirm('Удалить студента?')) return;
    await api('/student/' + id, 'DELETE');
    if (studentId === id) {
        studentId = undefined;
        studentDetails.hidden = true;
    }
    await loadStudents();
}));

bindForm(userForm, async (data) => {
    const selectedRoles = data.getAll('roles');
    if (!selectedRoles.length) throw new Error('Выберите хотя бы одну роль.');
    const payload = { email: data.get('email'), roles: selectedRoles };
    if (editingUser) {
        await api('/users/' + editingUser.id, 'PUT', { roles: selectedRoles });
    } else {
        payload.password = data.get('password');
        await api('/users/save', 'POST', payload);
    }
    resetUserForm();
    await loadUsers();
});
